package pe.edu.unmsm.sigdae.inbox;

import java.util.List;

/** Una pagina de casos del detective y el total del filtro (todas las paginas). */
public record PaginaCasos(List<Caso> filas, int total, int pagina, int tamano) {
    public int desde() { return filas.isEmpty() ? 0 : (pagina - 1) * tamano + 1; }
    public int hasta() { return (pagina - 1) * tamano + filas.size(); }
    public int paginas() { return Math.max(1, (total + tamano - 1) / tamano); }
    public boolean hayAnterior() { return pagina > 1; }
    public boolean haySiguiente() { return pagina < paginas(); }
}
