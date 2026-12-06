package pe.edu.unmsm.sigdae.inbox;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Un caso asignado al detective como principal (pkg_case_followup.list_my_cases). */
public record Caso(long id, LocalDateTime registrada, String estado, String modalidad, String sector,
                   String denunciante, BigDecimal monto, String moneda, String direccion,
                   LocalDateTime asignado, String solicitudPendiente) {
    public int anio() { return registrada.getYear(); }
}
