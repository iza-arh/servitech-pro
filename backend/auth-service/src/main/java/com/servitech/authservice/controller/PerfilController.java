package com.servitech.authservice.controller;

import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.servitech.authservice.dto.ClienteRequest;
import com.servitech.authservice.model.Cliente;
import com.servitech.authservice.model.Usuario;
import com.servitech.authservice.repository.ClienteRepository;
import com.servitech.authservice.repository.UsuarioRepository;

// Un usuario con rol CLIENTE ve y edita SOLO su propia ficha
@RestController
@RequestMapping("/api/perfil")
public class PerfilController {

    public static class PerfilRequest {
        public String nombre;
        public String telefono;
        public String correo;
        public String direccion;
    }

    public static class PasswordRequest {
        public String actual;
        public String nueva;
    }

    private final ClienteRepository clienteRepo;
    private final UsuarioRepository usuarioRepo;
    private final PasswordEncoder encoder;

    public PerfilController(ClienteRepository clienteRepo, UsuarioRepository usuarioRepo,
            PasswordEncoder encoder) {
        this.clienteRepo = clienteRepo;
        this.usuarioRepo = usuarioRepo;
        this.encoder = encoder;
    }

    private Usuario usuario(Authentication auth) {
        return usuarioRepo.findByUsername(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    @GetMapping
    public ResponseEntity<?> ver(Authentication auth) {
        Cliente c = clienteRepo.findByUsuarioId(usuario(auth).getId()).orElse(null);
        if (c == null) {
            return ResponseEntity.status(404).body("No hay ficha de cliente para este usuario");
        }
        return ResponseEntity.ok(c);
    }

    @PutMapping
    public ResponseEntity<?> actualizar(@RequestBody PerfilRequest req, Authentication auth) {
        Usuario u = usuario(auth);
        Cliente c = clienteRepo.findByUsuarioId(u.getId()).orElse(null);
        if (c == null) {
            return ResponseEntity.status(404).body("No hay ficha de cliente para este usuario");
        }
        if (req == null) {
            return ResponseEntity.badRequest().body("Faltan datos");
        }
        return aplicar(u, c, req.nombre, req.telefono, req.correo, req.direccion);
    }

    // Lo llama /api/sync: el cliente editó su ficha sin conexión y ahora la envía
    public ResponseEntity<?> actualizarDesdeSync(String clienteId, ClienteRequest req, Authentication auth) {
        Usuario u = usuario(auth);
        Cliente c = clienteRepo.findByUsuarioId(u.getId()).orElse(null);
        if (c == null || clienteId == null || !c.getId().equals(clienteId)) {
            return ResponseEntity.status(403).body("Solo puedes actualizar tus propios datos");
        }
        if (req == null) {
            return ResponseEntity.badRequest().body("Faltan datos");
        }
        return aplicar(u, c, req.getNombre(), req.getTelefono(), req.getCorreo(), req.getDireccion());
    }

    private ResponseEntity<?> aplicar(Usuario u, Cliente c, String nombre, String telefono,
            String correo, String direccion) {
        // Se valida en una copia, para no tocar la ficha guardada si algo falla
        Cliente nuevo = new Cliente();
        try {
            nuevo.setNombre(nombre);
            nuevo.setTelefono(telefono);
            nuevo.setCorreo(correo);
            nuevo.setDireccion(direccion);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
        if (nuevo.getNombre().length() < 2 || nuevo.getNombre().length() > 100) {
            return ResponseEntity.badRequest().body("El nombre debe tener entre 2 y 100 caracteres.");
        }
        if (nuevo.getCorreo() != null && nuevo.getCorreo().length() > 100) {
            return ResponseEntity.badRequest().body("El correo no puede superar 100 caracteres.");
        }
        if (nuevo.getDireccion() != null && nuevo.getDireccion().length() > 255) {
            return ResponseEntity.badRequest().body("La dirección no puede superar 255 caracteres.");
        }

        c.setNombre(nuevo.getNombre());
        c.setTelefono(nuevo.getTelefono());
        c.setCorreo(nuevo.getCorreo());
        c.setDireccion(nuevo.getDireccion());
        c.setUpdatedAt(Instant.now()); // así el teléfono lo recibe en la próxima sincronización
        u.setNombre(nuevo.getNombre());
        usuarioRepo.save(u);
        return ResponseEntity.ok(clienteRepo.save(c));
    }

    @PutMapping("/password")
    public ResponseEntity<?> cambiarPassword(@RequestBody PasswordRequest req, Authentication auth) {
        Usuario u = usuario(auth);
        if (req == null || req.actual == null || req.nueva == null) {
            return ResponseEntity.badRequest().body("Faltan datos");
        }
        // Se responde 400 (no 401) para que la app no lo confunda con una sesión
        // vencida
        if (!encoder.matches(req.actual, u.getPasswordHash())) {
            return ResponseEntity.badRequest().body("La contraseña actual no es correcta");
        }
        if (req.nueva.length() < 8 || req.nueva.length() > 72) {
            return ResponseEntity.badRequest().body("La contraseña nueva debe tener entre 8 y 72 caracteres");
        }
        if (req.nueva.equals(req.actual)) {
            return ResponseEntity.badRequest().body("La contraseña nueva debe ser distinta de la actual");
        }
        u.setPasswordHash(encoder.encode(req.nueva));
        usuarioRepo.save(u);
        return ResponseEntity.noContent().build();
    }
}