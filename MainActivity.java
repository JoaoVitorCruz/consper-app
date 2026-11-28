package br.consper.cancela;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private TextView registro;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        int m = (int) (16 * getResources().getDisplayMetrics().density);
        tela.setPadding(m, m, m, m);

        TextView titulo = new TextView(this);
        titulo.setText("Cancela — teste de voz\n\n1. Toque em Iniciar turno\n"
                + "2. Bloqueie o celular\n3. Aperte o botão do fone e dite\n\n"
                + "Sem dizer nada é placa. Diga \"cartão\" ou \"ticket\" antes dos números.");
        titulo.setTextSize(17);
        tela.addView(titulo);

        SharedPreferences prefs = getSharedPreferences("cancela", MODE_PRIVATE);
        CheckBox mic = new CheckBox(this);
        mic.setText("Usar o microfone do fone Bluetooth");
        mic.setChecked(prefs.getBoolean("micBluetooth", true));
        mic.setOnCheckedChangeListener((v, on) ->
                prefs.edit().putBoolean("micBluetooth", on).apply());
        tela.addView(mic);

        tela.addView(botao("Iniciar turno", v -> iniciar()));
        Button ditar = botao("🎤  DITAR", v -> {
            if (TurnoService.ativo) enviar(TurnoService.DITAR);
            else Registro.add("Inicie o turno primeiro.");
        });
        ditar.setTextSize(24);
        ditar.setMinHeight(m * 6);
        tela.addView(ditar);
        tela.addView(botao("Encerrar turno", v ->
                stopService(new Intent(this, TurnoService.class))));
        tela.addView(botao("Copiar registro", v ->
                getSystemService(ClipboardManager.class).setPrimaryClip(
                        ClipData.newPlainText("registro", cabecalho() + Registro.texto()))));

        registro = new TextView(this);
        registro.setTextIsSelectable(true);
        ScrollView rolagem = new ScrollView(this);
        rolagem.addView(registro);
        tela.addView(rolagem);
        tela.setFitsSystemWindows(true);
        setContentView(tela);
    }

    private String cabecalho() {
        return Build.MANUFACTURER + " " + Build.MODEL + " / Android " + Build.VERSION.RELEASE + "\n";
    }

    private Button botao(String texto, View.OnClickListener acao) {
        Button b = new Button(this);
        b.setText(texto);
        b.setOnClickListener(acao);
        return b;
    }

    private void iniciar() {
        List<String> faltando = new ArrayList<>();
        if (!tem(Manifest.permission.RECORD_AUDIO)) faltando.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && !tem(Manifest.permission.POST_NOTIFICATIONS)) {
            faltando.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (faltando.isEmpty()) {
            ligarServico();
        } else {
            requestPermissions(faltando.toArray(new String[0]), 1);
        }
    }

    private boolean tem(String permissao) {
        return checkSelfPermission(permissao) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (tem(Manifest.permission.RECORD_AUDIO)) ligarServico();
        else Registro.add("Permita o microfone nas configurações do app.");
    }

    private void ligarServico() {
        startForegroundService(new Intent(this, TurnoService.class));
    }

    private void enviar(String acao) {
        startService(new Intent(this, TurnoService.class).setAction(acao));
    }

    @Override
    protected void onResume() {
        super.onResume();
        Registro.ouvir(() -> registro.setText(Registro.texto()));
        registro.setText(Registro.texto());
    }

    @Override
    protected void onPause() {
        Registro.ouvir(null);
        super.onPause();
    }
}
