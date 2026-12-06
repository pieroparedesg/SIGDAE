package pe.edu.unmsm.sigdae.inbox;

import java.math.BigDecimal;

/** Sector de la comisaria con un punto de referencia que cae dentro de el. */
public record SectorRef(long id, String nombre, BigDecimal latitud, BigDecimal longitud) { }
