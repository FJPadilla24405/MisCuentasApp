package service.perfil;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

import models.Usuario;
import service.DatabaseManager;
import service.auth.ContrasenaLocal;
import service.auth.SesionActual;
import service.sync.FirebaseAuthClient.AuthException;
import service.sync.MarcaSync;
import service.sync.SincronizacionService;

/**
 * Derecho de supresión (RGPD): borra la cuenta del usuario y todos sus datos. Si la cuenta está en Firebase, primero se
 * borran de allí sus datos y su cuenta de acceso; solo si eso va bien se borra lo de este equipo, así que sin conexión
 * no se borra nada y se puede reintentar (nunca queda una copia en la nube que el usuario crea borrada). Pide la
 * contraseña para confirmar. Usa la red: hay que llamarlo fuera de la hebra de JavaFX.
 *
 * @author Fco Padilla
 */
public class EliminarCuentaService {

    /**
     * Elimina la cuenta y todos los datos del usuario, en Firebase (si tiene cuenta allí) y en este equipo: movimientos,
     * reglas recurrentes, presupuestos, categorías, cuentas, el propio usuario, los colores personalizados y las marcas de
     * sincronización. Al terminar la sesión queda cerrada.
     * @param usuario: usuario de la sesión
     * @param contrasena: contraseña de la cuenta, para confirmar que quien pide borrar es su dueño
     * @throws IOException si no hay conexión, Firebase rechaza la petición o la contraseña no es correcta (AuthException)
     * @throws InterruptedException
     */
    public void eliminar(Usuario usuario, String contrasena) throws IOException, InterruptedException {
        if (contrasena == null || contrasena.isEmpty()) {
            throw new AuthException("MISSING_PASSWORD", "Escribe tu contraseña para confirmar.");
        }
        if (usuario.isSoloLocal()) {
            String huella = usuario.getPasswordHash();
            if (huella == null || huella.isBlank() || !ContrasenaLocal.verificar(contrasena, huella)) {
                throw new AuthException("INVALID_PASSWORD", "La contraseña no es correcta.");
            }
        } else {
            // Vuelve a iniciar sesión en Firebase (comprueba la contraseña), borra sus datos y después su cuenta de acceso
            new SincronizacionService().eliminarEnFirebase(usuario, contrasena);
        }
        eliminarLocal(usuario);
    }

    /**
     * Borra de este equipo todo lo del usuario. Va en una sola transacción: o se borra todo o no se borra nada.
     */
    private void eliminarLocal(Usuario usuario) {
        // La sesión se cierra antes de borrar para que los cambios no se apunten como pendientes de subir
        SesionActual.cerrar();
        DatabaseManager.enTransaccion(() -> {
            Connection conn = DatabaseManager.getConnection();
            int id = usuario.getId();
            try {
                // Hijos antes que padres. Las reglas recurrentes no llevan usuario: se borran las que se quedan sin movimientos
                ejecutar(conn, "DELETE FROM movimientos WHERE usuario_id = ?", id);
                ejecutar(conn, "DELETE FROM recurrentes WHERE NOT EXISTS (SELECT 1 FROM movimientos WHERE recurrente_id = recurrentes.id)");
                ejecutar(conn, "DELETE FROM presupuestos WHERE usuario_id = ?", id);
                ejecutar(conn, "DELETE FROM categorias WHERE usuario_id = ?", id);
                ejecutar(conn, "DELETE FROM cuentas WHERE usuario_id = ?", id);
                ejecutar(conn, "DELETE FROM usuarios WHERE id = ?", id);
            } catch (SQLException e) {
                throw new RuntimeException("Error borrando los datos de este equipo", e);
            }
            return null;
        });
        if (!usuario.isSoloLocal() && usuario.getFirebaseUid() != null) {
            MarcaSync.borrar(usuario.getFirebaseUid());
        }
        new TemaService().borrarColores(usuario);
    }

    private void ejecutar(Connection conn, String sql, Object... parametros) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                ps.setObject(i + 1, parametros[i]);
            }
            ps.executeUpdate();
        }
    }
}
