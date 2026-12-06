package pe.edu.unmsm.sigdae.mapa;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * Filtros del mapa del analista. Las fechas son dias de Lima (como las escribe el analista); la base guarda
 * las horas en UTC, asi que se convierten antes de consultar: {@code desde} inclusive y {@code hasta} inclusive
 * (se consulta hasta el inicio del dia siguiente, exclusivo).
 */
public record FiltroMapa(Long modalidadId, String estado, LocalDate desde, LocalDate hasta, Long sectorId) {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    public LocalDateTime desdeUtc() {
        return desde == null ? null : desde.atStartOfDay(LIMA).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    public LocalDateTime hastaUtcExclusivo() {
        return hasta == null ? null : hasta.plusDays(1).atStartOfDay(LIMA).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }
}
