package com.pkdose.service;

import java.text.Normalizer;
import java.util.Locale;

/** Chave de unicidade do nome: sem acentos, minúsculas, espaços colapsados. */
public final class NameNormalizer {
    private NameNormalizer() {}

    public static String limpar(String nome) {
        return nome == null ? "" : nome.strip().replaceAll("\\s+", " ");
    }

    public static String normalizar(String nome) {
        String s = Normalizer.normalize(limpar(nome), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return s.toLowerCase(Locale.ROOT);
    }
}
