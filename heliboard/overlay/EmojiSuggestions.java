// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Portuguese emoji suggestions for the strip, Samsung/Gboard style: typing a
 * related word offers the emoji as an extra suggestion. Exact word only
 * (accents/case ignored, simple plural tolerated) so it never interferes
 * with corrections: the emoji is inserted after the best correction and is
 * never appropriate for auto-correction.
 */
public final class EmojiSuggestions {
    private static final Map<String, String> BY_WORD = new HashMap<>();
    static {
        put("❤️", "amor", "coracao", "apaixonado", "apaixonada", "namoro");
        put("😍", "lindo", "linda", "maravilhoso", "maravilhosa", "perfeito", "perfeita");
        put("😊", "feliz", "alegria", "contente");
        put("😂", "risada", "engracado", "kkkk", "haha");
        put("😢", "triste", "choro", "chorando", "saudade");
        put("😡", "raiva", "bravo", "brava", "odio");
        put("😴", "sono", "cansado", "cansada", "dormir");
        put("🤔", "pensando", "duvida", "talvez");
        put("👍", "ok", "certo", "beleza", "positivo");
        put("👏", "parabens", "aplausos", "bravo");
        put("🙏", "obrigado", "obrigada", "agradeco", "porfavor");
        put("👋", "tchau", "adeus", "oi", "ola");
        put("😘", "beijo", "beijos");
        put("🤗", "abraco", "abracos");
        put("🎉", "festa", "comemoracao");
        put("🎂", "bolo", "aniversario");
        put("☕", "cafe", "cafezinho");
        put("🍺", "cerveja", "breja");
        put("🍕", "pizza");
        put("🍔", "hamburguer", "lanche");
        put("⚽", "futebol", "gol", "jogo");
        put("☀️", "sol", "ensolarado");
        put("🌧️", "chuva", "chovendo");
        put("🔥", "fogo", "quente");
        put("🌸", "flor", "flores", "primavera");
        put("🐱", "gato", "gatinho", "gata");
        put("🐶", "cachorro", "cachorrinho", "cao");
        put("🎵", "musica", "cancao");
        put("🎬", "filme", "cinema");
        put("📚", "livro", "livros", "leitura");
        put("💰", "dinheiro", "grana", "salario");
        put("💼", "trabalho", "emprego", "reuniao");
        put("🏠", "casa", "lar");
        put("🚗", "carro", "transito");
        put("✈️", "aviao", "viagem", "viajar");
        put("🏖️", "praia", "mar", "ferias");
        put("🎄", "natal");
        put("🥳", "ano", "reveillon");
        put("💪", "forca", "treino", "academia");
        put("❄️", "frio", "gelado", "inverno");
        put("⭐", "estrela", "brilho");
        put("✅", "pronto", "feito", "concluido");
        put("⏰", "hora", "horario", "acordar");
        put("📱", "celular", "telefone");
        put("💻", "computador", "notebook");
        put("🍿", "pipoca");
        put("🍷", "vinho");
        put("🥩", "churrasco", "carne");
        put("🌙", "noite", "lua", "boanoite");
        put("🌅", "amanhecer", "bomdia");
    }

    private EmojiSuggestions() {}

    private static void put(String emoji, String... words) {
        for (String word : words) BY_WORD.put(word, emoji);
    }

    static String normalize(String word) {
        if (word == null) return "";
        String stripped = Normalizer.normalize(word.trim().toLowerCase(Locale.ROOT),
                Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return stripped.replaceAll("[^a-z]", "");
    }

    /** Emoji for the typed word, or null. Exact match, plural -s tolerated. */
    public static String forWord(String typedWord) {
        String word = normalize(typedWord);
        if (word.length() < 2) return null;
        String emoji = BY_WORD.get(word);
        if (emoji == null && word.endsWith("s") && word.length() > 3) {
            emoji = BY_WORD.get(word.substring(0, word.length() - 1));
        }
        return emoji;
    }
}
