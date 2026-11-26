package com.iza.servitech_pro.data.remote.dto;

public class PerfilDto {

    public static class Perfil {
        public String id;
        public String nombre;
        public String telefono;
        public String correo;
        public String direccion;
    }

    public static class Actualizar {
        public String nombre;
        public String telefono;
        public String correo;
        public String direccion;
    }

    public static class Password {
        public String actual;
        public String nueva;
    }
}