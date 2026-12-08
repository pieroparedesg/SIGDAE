package pe.edu.unmsm.sigdae.inbox;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Types;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;
import pe.edu.unmsm.sigdae.auth.Rol;
import pe.edu.unmsm.sigdae.config.PoolsPorRol;

/**
 * Acciones sobre las denuncias con pkg_complaint_workflow (comisario) y pkg_case_followup (detective y
 * decision del comisario). Los procedimientos no hacen COMMIT: cada accion es una transaccion
 * (commit si sale bien, rollback si falla).
 */
@Repository
public class AccionesRepository {

    private static final Logger log = LoggerFactory.getLogger(AccionesRepository.class);

    private final PoolsPorRol pools;

    public AccionesRepository(PoolsPorRol pools) {
        this.pools = pools;
    }

    @FunctionalInterface
    private interface Parametros {
        void asignar(CallableStatement cs) throws SQLException;
    }

    // ---- comisario: validar, observar, asignar ---------------------------------------------------------
    /** RN07: valida la denuncia (REGISTERED a VALIDATED_BY_STATION). */
    public void validar(Rol rol, long actorId, long denunciaId) throws SQLException, AccionException {
        ejecutar(rol, "validar", "{ call sigdae.pkg_complaint_workflow.validate_complaint(?, ?) }", cs -> {
            cs.setLong(1, denunciaId);
            cs.setLong(2, actorId);
        }, null);
    }

    /** RN08: observa la denuncia; sigue REGISTERED y el motivo queda en status_history. */
    public void observar(Rol rol, long actorId, long denunciaId, String motivo) throws SQLException, AccionException {
        ejecutar(rol, "observar", "{ call sigdae.pkg_complaint_workflow.observe_complaint(?, ?, ?) }", cs -> {
            cs.setLong(1, denunciaId);
            cs.setLong(2, actorId);
            cs.setString(3, motivo);
        }, null);
    }

    /** RN09-RN11: asigna al detective principal (VALIDATED_BY_STATION a UNDER_INVESTIGATION). */
    public void asignar(Rol rol, long actorId, long denunciaId, DetectiveCarga detective) throws SQLException, AccionException {
        ejecutar(rol, "asignar", "{ call sigdae.pkg_complaint_workflow.assign_principal(?, ?, ?) }", cs -> {
            cs.setLong(1, denunciaId);
            cs.setLong(2, detective.id());
            cs.setLong(3, actorId);
        }, detective);
    }

    // ---- mesa: corregir una denuncia observada (script 38) ----------------------------------------------
    /** La mesa corrige una denuncia observada: dirección y aclaración; deja de contar como observada. */
    public void corregir(Rol rol, long oficialId, long denunciaId, String direccion, String aclaracion)
            throws SQLException, AccionException {
        ejecutar(rol, "corregir", "{ call sigdae.pkg_ui_workflow.correct_complaint(?, ?, ?, ?) }", cs -> {
            cs.setLong(1, denunciaId);
            cs.setLong(2, oficialId);
            if (direccion == null || direccion.isBlank()) cs.setNull(3, Types.VARCHAR); else cs.setString(3, direccion);
            cs.setString(4, aclaracion);
        }, null);
    }

    // ---- detective: avance y solicitudes ---------------------------------------------------------------
    /** Nota de avance en un caso abierto (queda en status_history con el mismo estado). */
    public void registrarAvance(Rol rol, long oficialId, long denunciaId, String nota) throws SQLException, AccionException {
        ejecutar(rol, "avance", "{ call sigdae.pkg_case_followup.record_progress(?, ?, ?) }", cs -> {
            cs.setLong(1, oficialId);
            cs.setLong(2, denunciaId);
            cs.setString(3, nota);
        }, null);
    }

    /** RN13: pide archivar un caso en investigacion; la autorizacion final es del comisario. */
    public void solicitarArchivo(Rol rol, long oficialId, long denunciaId, String motivo) throws SQLException, AccionException {
        ejecutar(rol, "solicitud", "{ call sigdae.pkg_case_followup.request_archive(?, ?, ?) }", cs -> {
            cs.setLong(1, oficialId);
            cs.setLong(2, denunciaId);
            cs.setString(3, motivo);
        }, null);
    }

    /** RN18: pide derivar a Fiscalia un caso con intervencion programada, con el informe del detective. */
    public void solicitarDerivacion(Rol rol, long oficialId, long denunciaId, String informe) throws SQLException, AccionException {
        ejecutar(rol, "solicitud", "{ call sigdae.pkg_case_followup.request_referral(?, ?, ?) }", cs -> {
            cs.setLong(1, oficialId);
            cs.setLong(2, denunciaId);
            cs.setString(3, informe);
        }, null);
    }

    // ---- comisario: decision sobre las solicitudes -----------------------------------------------------
    /** Aprueba: un archivo llama a archive_early; una derivacion llama a refer_to_prosecutor (necesita la fiscalia). */
    public void aprobar(Rol rol, long comisarioId, long solicitudId, Long fiscaliaId) throws SQLException, AccionException {
        ejecutar(rol, "decision", "{ call sigdae.pkg_case_followup.approve_request(?, ?, ?) }", cs -> {
            cs.setLong(1, comisarioId);
            cs.setLong(2, solicitudId);
            if (fiscaliaId == null) {
                cs.setNull(3, Types.NUMERIC);
            } else {
                cs.setLong(3, fiscaliaId);
            }
        }, null);
    }

    /** Rechaza con motivo obligatorio; el caso conserva su estado. */
    public void rechazar(Rol rol, long comisarioId, long solicitudId, String motivo) throws SQLException, AccionException {
        ejecutar(rol, "decision", "{ call sigdae.pkg_case_followup.reject_request(?, ?, ?) }", cs -> {
            cs.setLong(1, comisarioId);
            cs.setLong(2, solicitudId);
            cs.setString(3, motivo);
        }, null);
    }

    // ---- comun ------------------------------------------------------------------------------------------
    private void ejecutar(Rol rol, String accion, String llamada, Parametros parametros, DetectiveCarga detective)
            throws SQLException, AccionException {
        try (Connection cn = pools.de(rol).getConnection()) {
            cn.setAutoCommit(false);
            try (CallableStatement cs = cn.prepareCall(llamada)) {
                parametros.asignar(cs);
                cs.execute();
                cn.commit();
            } catch (SQLException e) {
                cn.rollback();
                int ora = codigoOracle(e);
                log.warn("Accion {} rechazada o fallida (ORA-{})", accion, String.format("%05d", ora));
                String msg = mensaje(ora, accion, detective);
                if (msg != null) {
                    throw new AccionException(msg);
                }
                throw e;
            }
        }
    }

    private static int codigoOracle(Throwable t) {
        for (Throwable x = t; x != null; x = x.getCause()) {
            if (x instanceof SQLException s && s.getErrorCode() != 0) {
                return s.getErrorCode();
            }
        }
        return 0;
    }

    /** Errores de las reglas de negocio (scripts 12, 13 y 32) en lenguaje claro. */
    static String mensaje(int ora, String accion, DetectiveCarga detective) {
        return switch (ora) {
            case 20011 -> detective == null
                    ? "El detective elegido ya tiene el máximo de casos activos. Elija otro detective."
                    : detective.nombre() + " ya tiene " + detective.limite() + " casos activos, que es el máximo permitido. "
                      + "Elija otro detective o espere a que cierre alguno de sus casos.";
            case 20012 -> "Ese cambio no es posible desde el estado actual de la denuncia.";
            case 20013 -> "El archivo anticipado necesita un motivo.";
            case 20015 -> "La denuncia ya está cerrada (resuelta o archivada) y no admite cambios.";
            case 20017 -> "Solo se puede asignar detective a una denuncia validada por el comisario.";
            case 20020 -> "La derivación a Fiscalía necesita el informe del detective principal y la autorización del comisario.";
            case 20021 -> "Solo el comisario de la comisaría de la denuncia puede validarla.";
            case 20023 -> "Escriba el motivo de la observación.";
            case 20024 -> "Solo se puede observar una denuncia que sigue en estado «Registrada».";
            case 20031 -> "Este caso no está asignado a usted como detective principal.";
            case 20032 -> "Solo se puede registrar avance en un caso abierto (en investigación o con intervención programada).";
            case 20033 -> "El texto es obligatorio o es demasiado corto.";
            case 20034 -> "El texto es más largo de lo permitido.";
            case 20035 -> "Solo se puede pedir el archivo de un caso en investigación (RN13).";
            case 20036 -> "El caso ya tiene una solicitud pendiente de decisión del comisario.";
            case 20037 -> "Solo se puede pedir la derivación a Fiscalía cuando el caso tiene una intervención programada.";
            case 20038 -> "Esa solicitud ya fue decidida.";
            case 20039 -> "Solo el comisario de la comisaría puede decidir las solicitudes.";
            case 20040 -> "Elija la fiscalía a la que se deriva la denuncia.";
            case 20080 -> "La denuncia no está observada: no hay nada que corregir (puede que ya la haya corregido).";
            case 20081 -> "Solo la mesa de denuncias de la comisaría de la denuncia puede corregirla.";
            case 20082 -> "La aclaración debe tener entre 5 y 280 caracteres y la dirección, como máximo 150.";
            case 20001 -> "La denuncia, la solicitud o el oficial indicado no existe."; 
            case 1 -> "solicitud".equals(accion)
                    ? "El caso ya tiene una solicitud pendiente de decisión del comisario."
                    : "La denuncia ya tiene un detective principal asignado.";
            case 2291 -> "Algún dato indicado no existe en el sistema.";
            // La base mide los textos en bytes (UTF-8): con tildes o «ñ» se llena antes que el contador de pantalla.
            case 12899, 1401 -> "El texto es demasiado largo: las tildes y la «ñ» ocupan el doble. Acórtelo un poco e intente nuevamente.";
            default -> null;
        };
    }
}
