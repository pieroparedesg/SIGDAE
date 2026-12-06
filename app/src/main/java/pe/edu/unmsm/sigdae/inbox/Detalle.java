package pe.edu.unmsm.sigdae.inbox;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Detalle de una denuncia de la comisaria del oficial (pkg_complaint_query.get_detail). */
public record Detalle(long id, LocalDateTime registrada, LocalDateTime ocurrio, String estado, boolean observada,
                      String modalidad, String sector, String denunciante, BigDecimal monto, String moneda,
                      String frecuencia, String direccion, String descripcion, String registradaPor,
                      Long detectiveId, String detective) {
    public int anio() { return registrada.getYear(); }
}
