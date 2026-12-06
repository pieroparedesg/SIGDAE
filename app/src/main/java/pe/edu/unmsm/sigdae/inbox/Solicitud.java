package pe.edu.unmsm.sigdae.inbox;

import java.time.LocalDateTime;

/** Solicitud del detective (archivo o derivacion) y, si ya se decidio, la decision del comisario. */
public record Solicitud(long id, String tipo, String motivo, LocalDateTime solicitada, String solicitante,
                        String estado, String decididaPor, LocalDateTime decidida, String notas) {
    public boolean pendiente() { return "PENDING".equals(estado); }
}
