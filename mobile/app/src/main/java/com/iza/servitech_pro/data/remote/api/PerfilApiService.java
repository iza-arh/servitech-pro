package com.iza.servitech_pro.data.remote.api;

import com.iza.servitech_pro.data.remote.dto.PerfilDto;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.PUT;

public interface PerfilApiService {
    @GET("api/perfil")
    Call<PerfilDto.Perfil> ver();

    @PUT("api/perfil")
    Call<PerfilDto.Perfil> actualizar(@Body PerfilDto.Actualizar body);

    @PUT("api/perfil/password")
    Call<Void> cambiarPassword(@Body PerfilDto.Password body);
}