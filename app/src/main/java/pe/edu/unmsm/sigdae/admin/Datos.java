package pe.edu.unmsm.sigdae.admin;

import java.util.List;

/** Filas que lee el administrador de datos (pkg_admin_query). Ninguna lleva datos de denunciantes. */
public final class Datos {

    private Datos() { }

    public record Item(long id, String nombre, String simbolo, long enUso) { }

    public record Oficial(long id, String cip, String nombres, String apellidos, long comisariaId, String comisaria,
                          long rangoId, String rango, long especialidadId, String especialidad, Long supervisorId,
                          String supervisor, String estado, long casosActivos) {
        public String nombreCompleto() { return nombres + " " + apellidos; }
    }

    public record Comisaria(long id, long divisionId, String division, String nombre, String direccion,
                            String telefono, long sectores, long oficiales) { }

    public record Sector(long id, long comisariaId, String comisaria, String nombre, String descripcion, long denuncias) { }

    public record Division(long id, String nombre, String zona, long comisarias) { }

    public record Pagina<T>(List<T> filas, int total, int pagina, int tamano) {
        public int desde() { return filas.isEmpty() ? 0 : (pagina - 1) * tamano + 1; }
        public int hasta() { return (pagina - 1) * tamano + filas.size(); }
        public int paginas() { return Math.max(1, (total + tamano - 1) / tamano); }
        public boolean hayAnterior() { return pagina > 1; }
        public boolean haySiguiente() { return pagina < paginas(); }
    }
}
