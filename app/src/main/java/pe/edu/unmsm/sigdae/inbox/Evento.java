package pe.edu.unmsm.sigdae.inbox;

import java.time.LocalDateTime;

/** Una fila de la cronologia (status_history) de una denuncia. */
public record Evento(String estado, String oficial, LocalDateTime fecha, String motivo) { }
