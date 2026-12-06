package pe.edu.unmsm.sigdae.inbox;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Una fila de la bandeja, tal como la devuelve pkg_complaint_query.list_inbox. */
public record Denuncia(long id, LocalDateTime registrada, String estado, boolean observada, String modalidad,
                       String sector, String denunciante, BigDecimal monto, String moneda, String direccion) {
    public int anio() { return registrada.getYear(); }
}
