package com.iza.servitech_pro.ui.perfil;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.textfield.TextInputLayout;
import com.iza.servitech_pro.R;
import com.iza.servitech_pro.data.local.AppDatabase;
import com.iza.servitech_pro.data.local.entity.ClienteEntity;
import com.iza.servitech_pro.data.repository.LocalStore;
import com.iza.servitech_pro.data.repository.SecurePrefs;
import com.iza.servitech_pro.data.sync.SyncEstado;
import com.iza.servitech_pro.data.sync.SyncManager;
import com.iza.servitech_pro.ui.common.Sesion;
import com.iza.servitech_pro.ui.common.SyncBarView;

import java.util.List;

public class PerfilActivity extends AppCompatActivity {

    // Mismas reglas que el servidor
    private static final String EMAIL = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[a-zA-Z]{2,}$";
    private static final String TELEFONO = "^[+]?[0-9\\s\\-()]{7,20}$";

    private final long horaInicio = System.currentTimeMillis();
    private ClienteEntity ficha; // la ficha local del cliente

    private TextInputLayout tilNombre, tilTelefono, tilCorreo, tilDireccion, tilActual, tilNueva, tilConfirmar;
    private EditText etNombre, etTelefono, etCorreo, etDireccion, etActual, etNueva, etConfirmar;
    private TextView tvPasswordPendiente, tvPasswordError;
    private View btnGuardar, btnPassword;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!Sesion.esCliente(this)) {
            finish(); // pantalla solo para clientes
            return;
        }
        setContentView(R.layout.activity_perfil);

        SyncBarView barra = findViewById(R.id.syncBar);
        barra.enlazar(this);

        tilNombre = findViewById(R.id.tilNombre);
        tilTelefono = findViewById(R.id.tilTelefono);
        tilCorreo = findViewById(R.id.tilCorreo);
        tilDireccion = findViewById(R.id.tilDireccion);
        tilActual = findViewById(R.id.tilActual);
        tilNueva = findViewById(R.id.tilNueva);
        tilConfirmar = findViewById(R.id.tilConfirmar);
        etNombre = findViewById(R.id.etNombre);
        etTelefono = findViewById(R.id.etTelefono);
        etCorreo = findViewById(R.id.etCorreo);
        etDireccion = findViewById(R.id.etDireccion);
        etActual = findViewById(R.id.etActual);
        etNueva = findViewById(R.id.etNueva);
        etConfirmar = findViewById(R.id.etConfirmar);
        tvPasswordPendiente = findViewById(R.id.tvPasswordPendiente);
        tvPasswordError = findViewById(R.id.tvPasswordError);
        btnGuardar = findViewById(R.id.btnGuardar);
        btnPassword = findViewById(R.id.btnPassword);

        findViewById(R.id.btnAtras).setOnClickListener(v -> finish());
        btnGuardar.setOnClickListener(v -> guardarDatos());
        btnPassword.setOnClickListener(v -> cambiarPassword());
        tvPasswordError.setOnClickListener(v -> {
            SecurePrefs.borrarErrorPassword(this);
            refrescarAvisosPassword();
        });

        cargarLocal();
        refrescarAvisosPassword();

        // Resultado del cambio de contraseña pendiente (solo de esta visita a la pantalla)
        SyncManager.getInstance(this).ultimoResultado().observe(this, r -> {
            if (r == null || r.fecha < horaInicio) {
                return;
            }
            if (r.passwordAplicada) {
                Toast.makeText(this, R.string.perfil_password_ok, Toast.LENGTH_SHORT).show();
            }
            if (r.errorPassword != null) {
                Toast.makeText(this, getString(R.string.perfil_password_error, r.errorPassword),
                        Toast.LENGTH_LONG).show();
            }
            refrescarAvisosPassword();
        });
    }

    private void mostrar(String nombre, String telefono, String correo, String direccion) {
        etNombre.setText(nombre);
        etTelefono.setText(telefono);
        etCorreo.setText(correo);
        etDireccion.setText(direccion);
    }

    // La ficha viene de la base local (sirve sin conexión)
    private void cargarLocal() {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            List<ClienteEntity> l = AppDatabase.getInstance(this).clienteDao().getActivos();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (l.isEmpty()) {
                    Toast.makeText(this, R.string.perfil_sin_datos, Toast.LENGTH_LONG).show();
                    btnGuardar.setEnabled(false);
                } else {
                    ficha = l.get(0);
                    mostrar(ficha.nombre, ficha.telefono, ficha.correo, ficha.direccion);
                }
            });
        });
    }

    private static ClienteEntity copiar(ClienteEntity o) {
        ClienteEntity c = new ClienteEntity();
        c.id = o.id;
        c.nombre = o.nombre;
        c.telefono = o.telefono;
        c.correo = o.correo;
        c.direccion = o.direccion;
        c.usuarioId = o.usuarioId;
        c.updatedAt = o.updatedAt;
        c.deletedAt = o.deletedAt;
        c.isSynced = o.isSynced;
        c.localTs = o.localTs;
        return c;
    }

    // ---------- Datos personales (se guardan en el teléfono y se sincronizan) ----------

    private void guardarDatos() {
        if (ficha == null) {
            return;
        }
        String nombre = etNombre.getText().toString().trim();
        String telefono = etTelefono.getText().toString().trim();
        String correo = etCorreo.getText().toString().trim();
        String direccion = etDireccion.getText().toString().trim();

        tilNombre.setError(null);
        tilTelefono.setError(null);
        tilCorreo.setError(null);
        tilDireccion.setError(null);
        boolean ok = true;
        if (nombre.length() < 2 || nombre.length() > 100) {
            tilNombre.setError(getString(R.string.perfil_err_nombre));
            ok = false;
        }
        if (!telefono.isEmpty() && !telefono.matches(TELEFONO)) {
            tilTelefono.setError(getString(R.string.perfil_err_telefono));
            ok = false;
        }
        if (!correo.isEmpty() && (!correo.matches(EMAIL) || correo.length() > 100)) {
            tilCorreo.setError(getString(R.string.perfil_err_correo));
            ok = false;
        }
        if (direccion.length() > 255) {
            tilDireccion.setError(getString(R.string.perfil_err_direccion));
            ok = false;
        }
        if (!ok) return;

        ClienteEntity c = copiar(ficha);
        c.nombre = nombre;
        c.telefono = telefono.isEmpty() ? null : telefono;
        c.correo = correo.isEmpty() ? null : correo;
        c.direccion = direccion.isEmpty() ? null : direccion;

        btnGuardar.setEnabled(false);
        AppDatabase.databaseWriteExecutor.execute(() -> {
            new LocalStore(this).guardarCliente(c);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                ficha = c;
                btnGuardar.setEnabled(true);
                getSharedPreferences("app_estado", MODE_PRIVATE).edit()
                        .putString("nombre_usuario", c.nombre).apply();
                SyncManager sync = SyncManager.getInstance(this);
                boolean sinRed = sync.estado().getValue() == SyncEstado.SIN_CONEXION;
                Toast.makeText(this, sinRed ? R.string.perfil_guardado_local : R.string.perfil_actualizado,
                        Toast.LENGTH_LONG).show();
                sync.sincronizar(); // si hay red, se envía enseguida
            });
        });
    }

    // ---------- Contraseña (se guarda cifrada y se envía cuando hay conexión) ----------

    private void refrescarAvisosPassword() {
        boolean pendiente = SecurePrefs.hayPasswordPendiente(this);
        String error = SecurePrefs.leerErrorPassword(this);
        tvPasswordPendiente.setVisibility(pendiente ? View.VISIBLE : View.GONE);
        btnPassword.setEnabled(!pendiente);
        if (error != null) {
            tvPasswordError.setText(getString(R.string.perfil_password_error, error));
            tvPasswordError.setVisibility(View.VISIBLE);
        } else {
            tvPasswordError.setVisibility(View.GONE);
        }
    }

    private void cambiarPassword() {
        String actual = etActual.getText().toString();
        String nueva = etNueva.getText().toString();
        String confirmar = etConfirmar.getText().toString();

        tilActual.setError(null);
        tilNueva.setError(null);
        tilConfirmar.setError(null);
        boolean ok = true;
        if (actual.isEmpty()) {
            tilActual.setError(getString(R.string.perfil_err_actual));
            ok = false;
        }
        if (nueva.length() < 8 || nueva.length() > 72) {
            tilNueva.setError(getString(R.string.perfil_err_nueva));
            ok = false;
        }
        if (!nueva.equals(confirmar)) {
            tilConfirmar.setError(getString(R.string.perfil_err_confirmar));
            ok = false;
        }
        if (!ok) return;

        if (SecurePrefs.hayPasswordPendiente(this)) {
            Toast.makeText(this, R.string.perfil_password_ya_pendiente, Toast.LENGTH_LONG).show();
            return;
        }

        SecurePrefs.guardarPasswordPendiente(this, actual, nueva);
        SecurePrefs.borrarErrorPassword(this);
        etActual.setText("");
        etNueva.setText("");
        etConfirmar.setText("");
        refrescarAvisosPassword();

        SyncManager sync = SyncManager.getInstance(this);
        if (sync.estado().getValue() == SyncEstado.SIN_CONEXION) {
            Toast.makeText(this, R.string.perfil_password_en_espera, Toast.LENGTH_LONG).show();
        }
        sync.sincronizar(); // con red, el cambio se envía enseguida
    }
}