package pt.ubi.di.pdm.vital.data.model;

import androidx.room.Embedded;

/**
 * Mensagem de chat acompanhada do nome e do papel do autor, para mostrar o
 * remetente sem fazer uma consulta extra por linha.
 */
public class MensagemComAutor {

    @Embedded
    public MensagemChat mensagem;

    public String autorNome;
    public PapelMembro autorPapel;
}
