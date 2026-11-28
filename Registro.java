package br.consper.cancela;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/** Registro em memória, mostrado na tela para diagnosticar o teste. */
final class Registro {
    private static final ArrayDeque<String> LINHAS = new ArrayDeque<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Runnable ouvinte;

    static synchronized void add(String msg) {
        Log.i("Cancela", msg);
        String hora = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
        LINHAS.addFirst(hora + "  " + msg);
        while (LINHAS.size() > 200) LINHAS.removeLast();
        if (ouvinte != null) MAIN.post(ouvinte);
    }

    static synchronized String texto() {
        return String.join("\n", LINHAS);
    }

    static synchronized void ouvir(Runnable r) {
        ouvinte = r;
    }
}
