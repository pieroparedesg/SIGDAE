package pe.edu.unmsm.sigdae.inbox;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Valida el formulario de denuncia nueva y lo convierte en {@link NuevaDenuncia}. */
public final class ValidadorDenuncia {

    public static final ZoneId LIMA = ZoneId.of("America/Lima");
    public static final Set<String> FRECUENCIAS = Set.of("ONE_TIME", "DAILY", "WEEKLY", "MONTHLY");
    public static final Set<String> CANALES = Set.of("IN_PERSON", "PHONE", "MESSAGING", "SOCIAL_MEDIA");
    private static final BigDecimal MONTO_MAX = new BigDecimal("9999999999.99");

    public record Resultado(Map<String, String> errores, NuevaDenuncia denuncia) {
        public boolean ok() { return errores.isEmpty(); }
    }

    private ValidadorDenuncia() { }

    public static Resultado validar(FormDenuncia f, List<Opcion> modalidades, List<Opcion> monedas,
                                    List<SectorRef> sectores, LocalDateTime ahoraLima) {
        Map<String, String> e = new LinkedHashMap<>();

        Long modalidad = idDe(f.modalidadId(), modalidades.stream().map(Opcion::id).toList());
        if (modalidad == null) e.put("modalidadId", "Elija la modalidad.");

        Optional<SectorRef> sector = Optional.ofNullable(idDe(f.sectorId(), sectores.stream().map(SectorRef::id).toList()))
                .flatMap(id -> sectores.stream().filter(s -> s.id() == id).findFirst());
        if (sector.isEmpty()) e.put("sectorId", "Elija el sector donde ocurrió el hecho.");

        LocalDateTime ocurrio = null;
        try {
            ocurrio = LocalDateTime.parse(limpio(f.ocurrio()));
            if (ocurrio.isAfter(ahoraLima)) {
                e.put("ocurrio", "La fecha del hecho no puede ser posterior a hoy.");
            }
        } catch (DateTimeParseException ex) {
            e.put("ocurrio", "Indique cuándo ocurrió el hecho.");
        }

        String direccion = limpio(f.direccion());
        if (direccion.isEmpty()) e.put("direccion", "Ingrese la dirección del hecho.");
        else if (direccion.length() > 150) e.put("direccion", "Use como máximo 150 caracteres.");

        String descripcion = limpio(f.descripcion());
        if (descripcion.length() < 10) e.put("descripcion", "Describa el hecho (mínimo 10 caracteres).");
        else if (descripcion.length() > 500) e.put("descripcion", "Use como máximo 500 caracteres.");

        String nombres = null, apellidos = null, dni = null, telefono = null;
        boolean protegida = false;
        if (!f.esAnonimo()) {
            nombres = limpio(f.nombres());
            apellidos = limpio(f.apellidos());
            dni = limpio(f.dni());
            telefono = limpio(f.telefono()).replaceAll("[\\s-]", "");
            if (nombres.isEmpty() || nombres.length() > 60) e.put("nombres", "Ingrese los nombres (máximo 60 caracteres).");
            if (apellidos.isEmpty() || apellidos.length() > 60) e.put("apellidos", "Ingrese los apellidos (máximo 60 caracteres).");
            if (!dni.matches("\\d{8}")) e.put("dni", "El DNI debe tener 8 dígitos.");
            if (!telefono.matches("\\+?\\d{6,14}")) e.put("telefono", "Ingrese un teléfono válido (solo dígitos).");
            protegida = f.protegida() != null;
        }

        BigDecimal monto = null;
        Long moneda = null;
        String montoTxt = limpio(f.monto()).replace(",", ".");
        if (!montoTxt.isEmpty()) {
            try {
                monto = new BigDecimal(montoTxt);
                if (monto.signum() <= 0 || monto.compareTo(MONTO_MAX) > 0 || monto.scale() > 2) {
                    e.put("monto", "Ingrese un monto mayor que cero, con hasta 2 decimales.");
                }
            } catch (NumberFormatException ex) {
                e.put("monto", "Ingrese un monto válido, por ejemplo 1500.50.");
            }
            moneda = idDe(f.monedaId(), monedas.stream().map(Opcion::id).toList());
            if (moneda == null) e.put("monedaId", "Elija la moneda del monto.");
        }
        String frecuencia = limpio(f.frecuencia());
        if (!frecuencia.isEmpty() && !FRECUENCIAS.contains(frecuencia)) e.put("frecuencia", "Elija una frecuencia válida.");

        // Punto marcado en el mapa (opcional: sin el, se usa el punto de referencia del sector). La base comprueba
        // que caiga dentro del sector elegido; aqui solo se exige que sea un numero dentro de Lima.
        BigDecimal latitud = null, longitud = null;
        String latTxt = limpio(f.latitud()), lonTxt = limpio(f.longitud());
        if (!latTxt.isEmpty() || !lonTxt.isEmpty()) {
            try {
                latitud = new BigDecimal(latTxt);
                longitud = new BigDecimal(lonTxt);
                if (latitud.compareTo(new BigDecimal("-13")) < 0 || latitud.compareTo(new BigDecimal("-11")) > 0
                        || longitud.compareTo(new BigDecimal("-78")) < 0 || longitud.compareTo(new BigDecimal("-76")) > 0) {
                    e.put("punto", "El punto marcado queda fuera de Lima. Márquelo dentro del sector elegido.");
                }
            } catch (NumberFormatException ex) {
                e.put("punto", "El punto marcado no es válido. Márquelo de nuevo en el mapa.");
            }
        }
        String canal = limpio(f.canal());
        if (!canal.isEmpty() && !CANALES.contains(canal)) e.put("canal", "Elija un medio válido.");

        if (!e.isEmpty()) {
            return new Resultado(e, null);
        }
        // La base guarda las horas en UTC (SYSTIMESTAMP): el hecho se convierte igual para que ocurrio <= registro.
        LocalDateTime ocurrioUtc = ocurrio.atZone(LIMA).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        return new Resultado(e, new NuevaDenuncia(modalidad, sector.get(), ocurrioUtc, descripcion, direccion,
                nombres, apellidos, dni, telefono, protegida, monto, moneda, frecuencia.isEmpty() ? null : frecuencia,
                latitud, longitud, canal.isEmpty() ? null : canal));
    }

    private static String limpio(String s) { return s == null ? "" : s.trim(); }

    private static Long idDe(String texto, List<Long> permitidos) {
        try {
            long v = Long.parseLong(limpio(texto));
            return permitidos.contains(v) ? v : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
