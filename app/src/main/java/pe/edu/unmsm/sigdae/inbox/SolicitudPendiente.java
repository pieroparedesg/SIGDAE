package pe.edu.unmsm.sigdae.inbox;

import java.time.LocalDateTime;

/** Solicitud pendiente de decision en la comisaria del comisario. */
public record SolicitudPendiente(long id, long denunciaId, String tipo, String motivo, LocalDateTime solicitada,
                                 String solicitante, String estadoCaso, String modalidad, String sector) { }
