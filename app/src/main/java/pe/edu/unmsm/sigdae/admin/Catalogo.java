package pe.edu.unmsm.sigdae.admin;

import java.util.Arrays;
import java.util.Optional;

/** Catalogos que administra el administrador de datos. Los estados de denuncia son de solo lectura. */
public enum Catalogo {
    MODALIDADES("modalidades", "Modalidades", "modalidad", "denuncias", true, false),
    MONEDAS("monedas", "Monedas", "moneda", "denuncias", true, true),
    FISCALIAS("fiscalias", "Fiscalías", "fiscalía", "derivaciones", true, false),
    ESPECIALIDADES("especialidades", "Especialidades", "especialidad", "oficiales", true, false),
    RANGOS("rangos", "Rangos", "rango", "oficiales", true, false),
    ESTADOS("estados", "Estados de denuncia", "estado", "denuncias", false, false);

    private final String slug;
    private final String titulo;
    private final String singular;
    private final String usoEn;
    private final boolean editable;
    private final boolean conCodigo;

    Catalogo(String slug, String titulo, String singular, String usoEn, boolean editable, boolean conCodigo) {
        this.slug = slug;
        this.titulo = titulo;
        this.singular = singular;
        this.usoEn = usoEn;
        this.editable = editable;
        this.conCodigo = conCodigo;
    }

    public String slug() { return slug; }
    public String titulo() { return titulo; }
    public String singular() { return singular; }
    /** Que se cuenta como «uso» (denuncias, derivaciones u oficiales). */
    public String usoEn() { return usoEn; }
    public boolean editable() { return editable; }
    /** Moneda: lleva codigo y simbolo en vez de un nombre. */
    public boolean conCodigo() { return conCodigo; }

    public static Optional<Catalogo> deSlug(String s) {
        return Arrays.stream(values()).filter(c -> c.slug.equals(s)).findFirst();
    }

    /** Nombres que usan las reglas del sistema: no se renombran ni se borran desde la aplicacion. */
    public boolean esProtegido(String nombre) {
        return !editable
                || (this == RANGOS && "COMMANDER".equals(nombre))
                || (this == ESPECIALIDADES && "INVESTIGATION".equals(nombre));
    }
}
