package br.consper.cancela;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Mesmo conversor de fala para placa do site (plate-voice.js). */
final class PlateParser {
    private static final Map<String, Character> FONETICO = new LinkedHashMap<>();
    private static final Set<String> IGNORADAS = new HashSet<>(Arrays.asList(
            "o", "a", "os", "as", "uns", "umas", "e", "eh", "de", "do", "da", "dos", "das", "em", "no", "na", "nos", "nas", "por", "pelo", "pela", "pelos", "pelas", "pra", "para", "pro", "pros", "pras", "com", "sem", "que", "quem", "qual", "quais", "placa", "letra", "numero"));
    private static final List<String> APAGAR =
            Arrays.asList("apagar", "apaga", "apague", "corrigir", "corrige");
    private static final List<String> LIMPAR =
            Arrays.asList("limpar", "limpa", "limpe", "recomecar", "recomeca");

    static {
        FONETICO.put("alfa", 'A');
        FONETICO.put("alpha", 'A');
        FONETICO.put("alfah", 'A');
        FONETICO.put("bravo", 'B');
        FONETICO.put("charlie", 'C');
        FONETICO.put("charli", 'C');
        FONETICO.put("charly", 'C');
        FONETICO.put("delta", 'D');
        FONETICO.put("echo", 'E');
        FONETICO.put("eco", 'E');
        FONETICO.put("foxtrot", 'F');
        FONETICO.put("foxtrote", 'F');
        FONETICO.put("fox", 'F');
        FONETICO.put("golf", 'G');
        FONETICO.put("golfe", 'G');
        FONETICO.put("hotel", 'H');
        FONETICO.put("india", 'I');
        FONETICO.put("indio", 'I');
        FONETICO.put("juliet", 'J');
        FONETICO.put("julieta", 'J');
        FONETICO.put("juliete", 'J');
        FONETICO.put("kilo", 'K');
        FONETICO.put("quilo", 'K');
        FONETICO.put("lima", 'L');
        FONETICO.put("mike", 'M');
        FONETICO.put("maike", 'M');
        FONETICO.put("november", 'N');
        FONETICO.put("novembro", 'N');
        FONETICO.put("oscar", 'O');
        FONETICO.put("papa", 'P');
        FONETICO.put("papai", 'P');
        FONETICO.put("quebec", 'Q');
        FONETICO.put("quebeque", 'Q');
        FONETICO.put("romeo", 'R');
        FONETICO.put("romeu", 'R');
        FONETICO.put("sierra", 'S');
        FONETICO.put("serra", 'S');
        FONETICO.put("tango", 'T');
        FONETICO.put("uniform", 'U');
        FONETICO.put("uniforme", 'U');
        FONETICO.put("victor", 'V');
        FONETICO.put("vitor", 'V');
        FONETICO.put("whiskey", 'W');
        FONETICO.put("whisky", 'W');
        FONETICO.put("uisque", 'W');
        FONETICO.put("xray", 'X');
        FONETICO.put("xis", 'X');
        FONETICO.put("xingu", 'X');
        FONETICO.put("yankee", 'Y');
        FONETICO.put("ianqui", 'Y');
        FONETICO.put("zulu", 'Z');
        FONETICO.put("zulo", 'Z');
        FONETICO.put("zero", '0');
        FONETICO.put("zerou", '0');
        FONETICO.put("um", '1');
        FONETICO.put("uma", '1');
        FONETICO.put("dois", '2');
        FONETICO.put("duas", '2');
        FONETICO.put("tres", '3');
        FONETICO.put("quatro", '4');
        FONETICO.put("cinco", '5');
        FONETICO.put("seis", '6');
        FONETICO.put("meia", '6');
        FONETICO.put("sete", '7');
        FONETICO.put("oito", '8');
        FONETICO.put("nove", '9');
        FONETICO.put("negativo", '0');
        FONETICO.put("primeiro", '1');
        FONETICO.put("primo", '1');
        FONETICO.put("primeirao", '1');
        FONETICO.put("segundo", '2');
        FONETICO.put("segundao", '2');
        FONETICO.put("terceiro", '3');
        FONETICO.put("terceirao", '3');
        FONETICO.put("quarto", '4');
        FONETICO.put("quartao", '4');
        FONETICO.put("quinto", '5');
        FONETICO.put("quintao", '5');
        FONETICO.put("sexto", '6');
        FONETICO.put("sextao", '6');
        FONETICO.put("setimo", '7');
        FONETICO.put("setimao", '7');
        FONETICO.put("oitavo", '8');
        FONETICO.put("oitavao", '8');
        FONETICO.put("nono", '9');
        FONETICO.put("nonao", '9');
        FONETICO.put("decimo", '0');
    }

    private static String normalizar(String t) {
        return Normalizer.normalize(t.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("[^a-z0-9]", "");
    }

    // 'L' letra, 'D' número, '*' qualquer (Mercosul e antiga)
    private static char tipoEsperado(int i) {
        if (i < 3) return 'L';
        if (i == 4) return '*';
        return 'D';
    }

    private static char tipo(char c) {
        return c >= '0' && c <= '9' ? 'D' : 'L';
    }

    private static int distancia(String a, String b, int max) {
        if (Math.abs(a.length() - b.length()) > max) return max + 1;
        int[] ant = new int[b.length() + 1];
        int[] atual = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) ant[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            atual[0] = i;
            int menor = i;
            for (int j = 1; j <= b.length(); j++) {
                int custo = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                atual[j] = Math.min(Math.min(ant[j] + 1, atual[j - 1] + 1), ant[j - 1] + custo);
                menor = Math.min(menor, atual[j]);
            }
            if (menor > max) return max + 1;
            int[] troca = ant;
            ant = atual;
            atual = troca;
        }
        return ant[b.length()];
    }

    private static Character aproximar(String palavra, char esperado) {
        if (palavra.length() < 3) return null;
        Character melhor = null;
        double notaMelhor = 0;
        double notaSegundo = -1;
        for (Map.Entry<String, Character> e : FONETICO.entrySet()) {
            char c = e.getValue();
            if (esperado != '*' && tipo(c) != esperado) continue;
            int tam = Math.max(palavra.length(), e.getKey().length());
            int max = (int) Math.floor(tam * (1 - 0.65));
            int d = distancia(palavra, e.getKey(), max);
            if (d > max) continue;
            double nota = 1 - (double) d / tam;
            if (melhor == null || nota > notaMelhor) {
                if (melhor != null && melhor != c) notaSegundo = notaMelhor;
                melhor = c;
                notaMelhor = nota;
            } else if (c != melhor && nota > notaSegundo) {
                notaSegundo = nota;
            }
        }
        // empate entre caracteres diferentes: melhor não chutar
        if (melhor != null && notaSegundo >= 0 && notaMelhor - notaSegundo < 0.1) return null;
        return melhor;
    }

    private static final String PREFIXO_TICKET = "26000";
    private static final Map<String, Modo> PALAVRAS_MODO = new LinkedHashMap<>();

    static {
        PALAVRAS_MODO.put("placa", Modo.PLACA);
        PALAVRAS_MODO.put("cartao", Modo.CARTAO);
        for (String p : new String[] {"ticket", "tickete", "tiket", "tikete", "tiquet", "tiquete"}) {
            PALAVRAS_MODO.put(p, Modo.TICKET);
        }
    }

    /** Sem dizer nada é placa; "cartão" e "ticket" mudam o tipo de consulta. */
    enum Modo {
        PLACA("Placa", 7), CARTAO("Cartão", 6), TICKET("Ticket", 13);

        final String nome;
        final int tamanho;

        Modo(String nome, int tamanho) {
            this.nome = nome;
            this.tamanho = tamanho;
        }

        String prefixo() {
            return this == TICKET ? PREFIXO_TICKET : "";
        }
    }

    /** O que já foi ditado. */
    static final class Ditado {
        Modo modo = Modo.PLACA;
        final List<Character> chars = new ArrayList<>();
        // dígitos do prefixo do ticket repetidos em voz alta; null = não aplicável
        private String eco;

        void reiniciar(Modo novo) {
            modo = novo;
            chars.clear();
            for (char c : novo.prefixo().toCharArray()) chars.add(c);
            eco = novo.prefixo().isEmpty() ? null : "";
        }

        boolean completo() {
            return chars.size() >= modo.tamanho;
        }

        boolean vazio() {
            return chars.size() <= modo.prefixo().length();
        }

        private void colocar(char c) {
            if (!completo()) chars.add(c);
        }

        // No ticket o "26000" já vem preenchido: se for falado, não duplica
        private void adicionar(char c) {
            if (eco != null) {
                if (PREFIXO_TICKET.startsWith(eco + c)) {
                    eco += c;
                    if (eco.equals(PREFIXO_TICKET)) eco = null;
                    return;
                }
                String guardado = eco;
                eco = null;
                for (char g : guardado.toCharArray()) colocar(g);
            }
            colocar(c);
        }
    }

    static void aplicar(Ditado d, String fala) {
        for (String bruto : fala.trim().split("\\s+")) {
            String t = normalizar(bruto);
            if (t.isEmpty()) continue;
            Modo pedido = PALAVRAS_MODO.get(t);
            if (pedido != null) {
                // "placa" no meio de uma placa é só palavra de apoio
                if (pedido != Modo.PLACA || d.modo != Modo.PLACA) d.reiniciar(pedido);
            } else if (LIMPAR.contains(t)) {
                d.reiniciar(d.modo);
            } else if (APAGAR.contains(t)) {
                if (d.eco != null && !d.eco.isEmpty()) {
                    d.eco = "";
                } else if (!d.vazio()) {
                    d.chars.remove(d.chars.size() - 1);
                    d.eco = null;
                }
            } else if (d.completo()) {
                continue;
            } else if (d.modo != Modo.PLACA) {
                somenteNumeros(d, t);
            } else if (FONETICO.containsKey(t)) {
                d.adicionar(FONETICO.get(t));
            } else if (IGNORADAS.contains(t)) {
                continue;
            } else if (t.length() == 1 || t.matches(".*[0-9].*")) {
                for (char c : t.toUpperCase(Locale.ROOT).toCharArray()) d.adicionar(c);
            } else {
                Character c = aproximar(t, tipoEsperado(d.chars.size()));
                if (c != null) d.adicionar(c);
            }
        }
    }

    private static void somenteNumeros(Ditado d, String t) {
        if (t.equals("mil") && "26".equals(d.eco)) {
            d.eco = null;
        } else if (t.matches(".*[0-9].*")) {
            for (char c : t.replaceAll("[^0-9]", "").toCharArray()) d.adicionar(c);
        } else if (FONETICO.containsKey(t) && tipo(FONETICO.get(t)) == 'D') {
            d.adicionar(FONETICO.get(t));
        } else if (!IGNORADAS.contains(t) && t.length() > 1) {
            Character c = aproximar(t, 'D');
            if (c != null) d.adicionar(c);
        }
    }

    static String texto(List<Character> placa) {
        StringBuilder s = new StringBuilder();
        for (char c : placa) s.append(c);
        return s.toString();
    }

    static String soletrar(List<Character> placa) {
        StringBuilder s = new StringBuilder();
        for (char c : placa) {
            if (s.length() > 0) s.append(", ");
            s.append(c);
        }
        return s.toString();
    }
}
