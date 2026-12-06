package pe.edu.unmsm.sigdae.inbox;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** La base guarda las horas en UTC (SYSTIMESTAMP): se muestran en hora de Lima. */
public final class Horas {
    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private Horas() { }

    public static LocalDateTime aLima(LocalDateTime utc) {
        return utc == null ? null : utc.atZone(ZoneOffset.UTC).withZoneSameInstant(LIMA).toLocalDateTime();
    }
}
