package pe.edu.unmsm.sigdae.inbox;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Datos ya validados de una denuncia nueva. {@code dni} nulo = denunciante anonimo. */
public record NuevaDenuncia(long modalidadId, SectorRef sector, LocalDateTime ocurrioUtc, String descripcion,
                            String direccion, String nombres, String apellidos, String dni, String telefono,
                            boolean identidadProtegida, BigDecimal monto, Long monedaId, String frecuencia,
                            BigDecimal latitud, BigDecimal longitud, String canal) { }
