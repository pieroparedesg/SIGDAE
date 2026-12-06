package pe.edu.unmsm.sigdae.inbox;

import java.util.List;

/** Una pagina de resultados y el total de filas del filtro (todas las paginas). */
public record PaginaDenuncias(List<Denuncia> filas, int total, int pagina, int tamano) {
    public int desde() { return filas.isEmpty() ? 0 : (pagina - 1) * tamano + 1; }
    public int hasta() { return (pagina - 1) * tamano + filas.size(); }
    public int paginas() { return Math.max(1, (total + tamano - 1) / tamano); }
    public boolean hayAnterior() { return pagina > 1; }
    public boolean haySiguiente() { return pagina < paginas(); }
}
