package br.consper.cancela;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.ToneGenerator;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Serviço do turno: fica ativo com a tela bloqueada, recebe o botão do fone,
 * ouve a placa e responde por voz. Esta versão ainda não faz consultas.
 */
public class TurnoService extends Service {
    static final String DITAR = "br.consper.cancela.DITAR";
    static final String ENCERRAR = "br.consper.cancela.ENCERRAR";
    static volatile boolean ativo;

    private static final String CANAL = "turno";
    private static final long LIMITE_DITADO_MS = 20000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private AudioManager audio;
    private MediaSession sessao;
    private AudioTrack silencio;
    private PowerManager.WakeLock wakeLock;
    private AudioFocusRequest foco;
    private TextToSpeech voz;
    private boolean vozPronta;
    private SpeechRecognizer ouvido;
    private boolean ditando;
    private boolean usandoSco;
    private int geracao; // invalida retornos de reconhecimentos antigos
    private final PlateParser.Ditado ditado = new PlateParser.Ditado();
    private String parcial = "";

    private final Runnable limite = () -> terminar("Tempo esgotado.");

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        audio = getSystemService(AudioManager.class);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String acao = intent == null ? null : intent.getAction();
        if (ENCERRAR.equals(acao)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!ativo && !ligar()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (DITAR.equals(acao)) alternarDitado();
        return START_NOT_STICKY;
    }

    private boolean ligar() {
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(
                    CANAL, "Turno ativo", NotificationManager.IMPORTANCE_LOW));
            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(1, notificacao(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                        | ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(1, notificacao(),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            }
        } catch (RuntimeException e) {
            Registro.add("Não foi possível iniciar o turno: " + e.getMessage());
            return false;
        }
        ativo = true;

        wakeLock = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cancela:turno");
        wakeLock.acquire(12 * 60 * 60 * 1000L);

        voz = new TextToSpeech(this, status -> {
            if (voz == null) return;
            vozPronta = status == TextToSpeech.SUCCESS
                    && voz.setLanguage(new Locale("pt", "BR")) >= TextToSpeech.LANG_AVAILABLE;
            Registro.add(vozPronta ? "Voz de resposta pronta." : "Voz em português indisponível.");
            falar("Turno iniciado.");
        });

        criarSessao();
        tocarSilencio();
        Registro.add("Reconhecimento disponível: "
                + SpeechRecognizer.isRecognitionAvailable(this));
        Registro.add("Turno iniciado.");
        return true;
    }

    private Notification notificacao() {
        PendingIntent abrir = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CANAL)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Turno ativo")
                .setContentText("Botão do fone: placa, cartão ou ticket")
                .setContentIntent(abrir)
                .setOngoing(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(acaoNotificacao("Ditar", DITAR, 1))
                .addAction(acaoNotificacao("Encerrar", ENCERRAR, 2))
                .build();
    }

    private Notification.Action acaoNotificacao(String nome, String acao, int codigo) {
        PendingIntent pi = PendingIntent.getService(this, codigo,
                new Intent(this, TurnoService.class).setAction(acao),
                PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(null, nome, pi).build();
    }

    /* ---------- Botão do fone ---------- */

    private void criarSessao() {
        sessao = new MediaSession(this, "cancela");
        sessao.setCallback(new MediaSession.Callback() {
            @Override
            public boolean onMediaButtonEvent(Intent intent) {
                @SuppressWarnings("deprecation")
                KeyEvent ev = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
                if (ev == null) return false;
                if (ev.getAction() == KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) {
                    Registro.add("Botão: " + KeyEvent.keyCodeToString(ev.getKeyCode()));
                    switch (ev.getKeyCode()) {
                        case KeyEvent.KEYCODE_HEADSETHOOK:
                        case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                        case KeyEvent.KEYCODE_MEDIA_PLAY:
                        case KeyEvent.KEYCODE_MEDIA_PAUSE:
                            alternarDitado();
                            break;
                        default:
                            break;
                    }
                }
                return true;
            }
        }, main);
        sessao.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                        | PlaybackState.ACTION_PLAY_PAUSE)
                .setState(PlaybackState.STATE_PLAYING, 0, 1f)
                .build());
        sessao.setActive(true);
    }

    // O Android entrega o botão ao último app que tocou áudio: toca silêncio em loop.
    private void tocarSilencio() {
        int taxa = 8000;
        short[] amostras = new short[taxa];
        silencio = new AudioTrack.Builder()
                .setAudioAttributes(atributos())
                .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(taxa)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(amostras.length * 2)
                .build();
        silencio.write(amostras, 0, amostras.length);
        silencio.setLoopPoints(0, amostras.length, -1);
        silencio.play();
    }

    private static AudioAttributes atributos() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build();
    }

    /* ---------- Ditado ---------- */

    private void alternarDitado() {
        if (ditando) {
            terminar("Ditado parado.");
            return;
        }
        ditando = true;
        parcial = "";
        if (ditado.completo()) ditado.reiniciar(PlateParser.Modo.PLACA);
        if (voz != null) voz.stop();

        foco = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(atributos())
                .build();
        audio.requestAudioFocus(foco);

        usandoSco = getSharedPreferences("cancela", MODE_PRIVATE)
                .getBoolean("micBluetooth", true) && ligarSco();
        Registro.add(usandoSco ? "Usando microfone Bluetooth." : "Usando microfone padrão.");

        int atual = ++geracao;
        // o canal do microfone Bluetooth leva um instante para abrir
        main.postDelayed(() -> {
            if (!ditando || atual != geracao) return;
            bipe(ToneGenerator.TONE_PROP_BEEP);
            main.postDelayed(() -> {
                if (!ditando || atual != geracao) return;
                main.postDelayed(limite, LIMITE_DITADO_MS);
                ouvir();
            }, 250);
        }, usandoSco ? 900 : 100);
    }

    @SuppressWarnings("deprecation")
    private boolean ligarSco() {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                for (AudioDeviceInfo d : audio.getAvailableCommunicationDevices()) {
                    if (d.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                            || d.getType() == AudioDeviceInfo.TYPE_BLE_HEADSET) {
                        audio.setMode(AudioManager.MODE_IN_COMMUNICATION);
                        if (audio.setCommunicationDevice(d)) return true;
                        audio.setMode(AudioManager.MODE_NORMAL);
                    }
                }
                return false;
            }
            for (AudioDeviceInfo d : audio.getDevices(AudioManager.GET_DEVICES_INPUTS)) {
                if (d.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) {
                    audio.startBluetoothSco();
                    audio.setBluetoothScoOn(true);
                    return true;
                }
            }
        } catch (RuntimeException e) {
            Registro.add("Falha no microfone Bluetooth: " + e.getMessage());
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    private void desligarSco() {
        if (!usandoSco) return;
        usandoSco = false;
        if (Build.VERSION.SDK_INT >= 31) {
            audio.clearCommunicationDevice();
        } else {
            audio.setBluetoothScoOn(false);
            audio.stopBluetoothSco();
        }
        audio.setMode(AudioManager.MODE_NORMAL);
    }

    private void bipe(int tom) {
        try {
            ToneGenerator t = new ToneGenerator(usandoSco
                    ? AudioManager.STREAM_VOICE_CALL : AudioManager.STREAM_MUSIC, 80);
            t.startTone(tom, 180);
            main.postDelayed(t::release, 400);
        } catch (RuntimeException e) {
            Registro.add("Bipe indisponível.");
        }
    }

    // Cada reconhecimento termina numa pausa; reabre até completar a placa.
    private void ouvir() {
        soltarOuvido();
        final int atual = ++geracao;
        parcial = "";
        try {
            ouvido = SpeechRecognizer.createSpeechRecognizer(this);
            ouvido.setRecognitionListener(new RecognitionListener() {
                private boolean valido() {
                    return ditando && atual == geracao;
                }

                @Override
                public void onResults(Bundle b) {
                    if (valido()) processar(primeiro(b));
                }

                @Override
                public void onPartialResults(Bundle b) {
                    if (valido()) parcial = primeiro(b);
                }

                @Override
                public void onError(int erro) {
                    if (!valido()) return;
                    Registro.add("Reconhecimento: código " + erro);
                    if (erro == SpeechRecognizer.ERROR_NO_MATCH
                            || erro == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        if (parcial.isEmpty()) main.postDelayed(() -> {
                            if (valido()) ouvir();
                        }, 200);
                        else processar(parcial);
                    } else {
                        terminar("Erro no reconhecimento, código " + erro + ".");
                    }
                }

                @Override public void onReadyForSpeech(Bundle b) { }
                @Override public void onBeginningOfSpeech() { }
                @Override public void onRmsChanged(float v) { }
                @Override public void onBufferReceived(byte[] b) { }
                @Override public void onEndOfSpeech() { }
                @Override public void onEvent(int tipo, Bundle b) { }
            });
            ouvido.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true));
        } catch (RuntimeException e) {
            terminar("Não foi possível abrir o microfone.");
        }
    }

    private static String primeiro(Bundle b) {
        ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return r == null || r.isEmpty() ? "" : r.get(0);
    }

    private void processar(String texto) {
        Registro.add("Ouvi: \"" + texto + "\"");
        parcial = "";
        PlateParser.aplicar(ditado, texto);
        Registro.add(ditado.modo.nome + ": " + PlateParser.texto(ditado.chars));
        if (ditado.completo()) terminar(null);
        else main.postDelayed(new Runnable() {
            private final int atual = geracao;

            @Override
            public void run() {
                if (ditando && atual == geracao) ouvir();
            }
        }, 200);
    }

    private void soltarOuvido() {
        if (ouvido == null) return;
        try {
            ouvido.destroy();
        } catch (RuntimeException ignored) {
            // o serviço de voz pode já ter se desconectado
        }
        ouvido = null;
    }

    private void encerrarAudioDoDitado() {
        ditando = false;
        geracao++;
        main.removeCallbacks(limite);
        soltarOuvido();
        desligarSco();
        if (foco != null) {
            audio.abandonAudioFocusRequest(foco);
            foco = null;
        }
    }

    private void terminar(String motivo) {
        if (!ditando) return;
        encerrarAudioDoDitado();
        String letras = PlateParser.soletrar(ditado.chars);
        String resposta;
        if (ditado.completo()) {
            resposta = ditado.modo.nome + " " + letras + ".";
        } else {
            resposta = (motivo == null ? "" : motivo + " ")
                    + (ditado.vazio() ? ditado.modo.nome + ", nada ditado ainda."
                    : ditado.modo.nome + " incompleto: " + letras + ". Aperte para continuar.");
        }
        Registro.add(resposta);
        // espera o fone voltar do modo microfone antes de falar
        int atual = geracao;
        main.postDelayed(() -> {
            if (atual == geracao) falar(resposta);
        }, 700);
    }

    private void falar(String texto) {
        if (voz == null || !vozPronta) return;
        voz.setAudioAttributes(atributos());
        voz.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "resposta");
    }

    @Override
    public void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if (ativo) {
            encerrarAudioDoDitado();
            ativo = false;
            Registro.add("Turno encerrado.");
        }
        if (sessao != null) sessao.release();
        if (silencio != null) silencio.release();
        if (voz != null) {
            voz.shutdown();
            voz = null;
        }
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }
}
