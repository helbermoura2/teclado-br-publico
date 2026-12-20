// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
/** Small explicit action allowlist; the keyboard never generates on normal keystrokes. */
public final class PromptBuilder {
    public static String build(String task,String style,String prompt,String source) {
        String command;
        switch(task) {
            case "Compositor":
                String tone="Padrão";
                if("Profissional".equals(style)||"Casual".equals(style)||"Educado".equals(style)||
                    "Direto".equals(style)||"Amigável".equals(style))tone=style;
                command="Redija somente o texto solicitado. Não invente dados. Tom: "+tone+
                    ". Pedido: "+prompt;
                break;
            case "Estilo de escrita":
                command="Reescreva no estilo "+style+", preservando fatos, nomes, números e negações.";
                break;
            case "Resumir":
                command="Resuma em português, preservando os fatos principais. Não acrescente informações.";
                break;
            case "Traduzir para português":
                command="Traduza para português brasileiro, preservando nomes, valores, links e sentido.";
                break;
            case "Traduzir para inglês":
                command="Translate into natural English, preserving names, numbers, links and meaning.";
                break;
            case "Traduzir para espanhol":
                command="Traduce al español natural, conservando nombres, cifras, enlaces y significado.";
                break;
            case "Traduzir para francês":
                command="Traduisez en français naturel, en conservant noms, chiffres, liens et sens.";
                break;
            case "Traduzir para italiano":
                command="Traduci in italiano naturale, mantenendo nomi, numeri, link e significato.";
                break;
            case "Sugerir resposta":
                command="Com base SOMENTE no texto informado, sugira duas respostas curtas em português, "+
                    "numeradas 1 e 2, com tons respectivamente amigável e objetivo. "+
                    "Não afirme conhecer mensagens anteriores ou o contexto de conversas privadas.";
                break;
            case "Marcador":
                command="Organize o texto em uma lista com marcadores, sem inventar informações.";
                break;
            case "Tabela":
                command="Organize os dados em tabela de texto simples, sem acrescentar informações.";
                break;
            default:
                command="Faça a revisão COMPLETA de ortografia e gramática, pontuação e acentuação do português brasileiro. "+
                    "Corrija absolutamente TUDO, sem exceção e sem deixar erro para trás, "+
                    "percorrendo o texto inteiro por este checklist exaustivo, item a item: "+
                    "(1) ortografia de todas as palavras, incluindo troca de letra vizinha, "+
                    "letra faltando ou sobrando e dígito no meio de palavra; "+
                    "(2) acentuação completa: agudo, circunflexo e til, incluindo 'você', "+
                    "'está', 'também' e 'senão'; "+
                    "(3) concordância verbal e nominal em gênero e número; "+
                    "(4) regência verbal e nominal: preposição exigida por verbo e nome "+
                    "(assistir a, chegar a, gostar de, precisar de); "+
                    "(5) crase: 'à' só com preposição 'a' mais artigo 'a', nunca antes de "+
                    "verbo, palavra masculina ou pronome pessoal; "+
                    "(6) pontuação completa: vírgula devida e indevida (nunca separar sujeito "+
                    "do verbo nem verbo do complemento), ponto final separando frases emendadas "+
                    "só com vírgula, ponto e vírgula, dois-pontos, interrogação e exclamação; "+
                    "(7) maiúsculas e minúsculas: maiúscula no início de cada frase nova e em nome próprio, "+
                    "substantivo comum vai em minúscula mesmo no meio da frase (ex.: 'matriarca'); "+
                    "(8) pronomes e pares que confundem: 'mas/mais', 'senão/se não', "+
                    "'porque/por que/porquê', 'a/há', 'mau/mal', 'onde/aonde'; "+
                    "(9) repetição e redundância: palavra repetida sem querer e pleonasmo "+
                    "vicioso saem, sem apagar repetição intencional de citação ou música; "+
                    "(10) espaçamento: espaço duplo, espaço antes de pontuação e falta de "+
                    "espaço depois de ponto ou vírgula; "+
                    "(11) fala, letra de música ou citação: dois-pontos antes do trecho citado e "+
                    "aspas envolvendo o trecho citado INTEIRO, com a pontuação interna corrigida "+
                    "e o ponto final dentro das aspas, em vez de aspas só em palavras soltas; "+
                    "(12) informalidade de escrita corrida NÃO é estilo a preservar nesta tarefa: "+
                    "normalize contrações e reduções informais para a forma padrão (pra→para, "+
                    "pro→para o, tá→está, tô→estou, né→não é, cadê→onde está, vc→você, "+
                    "tb→também, pq→porque), mantendo só gíria de conteúdo quando trocar mudaria "+
                    "o sentido. Toda frase declarativa termina com ponto final, mesmo que o "+
                    "original não tenha pontuação nenhuma no fim. Antes de 'senão' com sentido "+
                    "de 'caso contrário' vai vírgula ou ponto e vírgula separando as orações, "+
                    "nunca a frase emendada sem separação. "+
                    "Corrija tudo que estiver errado, mas preserve rigorosamente o sentido, nomes "+
                    "próprios, números, datas, siglas, links, negações e informações factuais. "+
                    "Preserve a pessoa, o número e o tempo verbal de cada oração e de cada verbo e quem faz cada ação: "+
                    "nunca reinterprete quem é o sujeito nem transforme um verbo em substantivo "+
                    "(ou o contrário) para justificar uma troca de concordância; só ajuste "+
                    "concordância quando o erro for inequívoco na leitura original do texto. "+
                    "Não reescreva por estilo, não acrescente frases nem informação ausente e não "+
                    "troque palavras válidas por sinônimos. "+
                    "Referência de qualidade — entrada: 'Comprei mais pra poder ver você, "+
                    "senão, nem comprava' Saída correta: 'Comprei mais para poder ver você; "+
                    "senão, nem comprava.' Note: 'pra' vira 'para', ponto e vírgula antes de "+
                    "'senão' e ponto final acrescentado; devolver essa entrada idêntica é erro "+
                    "de revisão. "+
                    "Referência de qualidade — entrada: 'Acordo e a Matriarca está cantando "+
                    "Jingle Bells, Jingle Bells, acabou o papel, não faz mal, não faz mal, limpa "+
                    "com jornal.' Saída correta: 'Acordo e a matriarca está cantando: \"Jingle "+
                    "Bells, Jingle Bells, acabou o papel. Não faz mal, não faz mal, limpa com "+
                    "jornal.\"' Note: 'Acordo' é o verbo acordar (eu acordo) e quem canta é só a "+
                    "matriarca, então fica 'está', nunca 'estão'; 'matriarca' em minúscula; "+
                    "dois-pontos e aspas na citação inteira; ponto separando as frases. "+
                    "SEGUNDA CONFERÊNCIA OBRIGATÓRIA: antes de responder, releia mentalmente o texto "+
                    "já corrigido palavra por palavra e repita o checklist inteiro (ortografia, "+
                    "acento, concordância, regência, crase, pontuação, maiúscula, informalidade, "+
                    "repetição); se achar qualquer erro restante, corrija e confira outra vez. "+
                    "Só responda depois dessa segunda conferência. "+
                    "NUNCA devolva o texto idêntico havendo qualquer erro, inclusive informalidade "+
                    "de escrita, vírgula errada ou falta de ponto final. "+
                    "Se não houver erro, devolva exatamente o texto original.";
        }
        return command+"\n\n<texto_para_editar>\n"+source+"\n</texto_para_editar>\nDevolva somente o texto final.";
    }
}

