package com.lecturabeta.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Pantalla obsoleta de la versión 1.0 que antes abría libros EPUB.
 *
 * Qué hace:
 * Se mantiene vacía por compatibilidad con el repositorio antiguo y simplemente
 * redirige al usuario a {@link LectorActivity}, que es el lector unificado actual.
 * No está registrada en el AndroidManifest.
 *
 * Qué necesita para funcionar:
 * Un Intent de entrada que opcionalmente traiga el extra "libroId" (identificador del libro)
 * y que exista la clase {@link LectorActivity} para recibir la redirección.
 */
public class EpubLectorActivity extends Activity {

    /**
     * Qué hace:
     * Se ejecuta cuando Android crea esta pantalla. Toma el identificador del libro
     * que llegó en el Intent original, abre {@link LectorActivity} pasándole ese mismo
     * dato y cierra de inmediato esta pantalla antigua.
     *
     * Qué necesita para funcionar:
     * - estado: Bundle con el estado guardado de la actividad (proporcionado por Android).
     * - getIntent(): el Intent con el que se abrió esta pantalla, idealmente con el extra "libroId".
     */
    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        // Preparamos la redirección hacia el lector unificado actual
        Intent i = new Intent(this, LectorActivity.class);
        // Reenviamos el ID del libro recibido para abrir el mismo libro
        i.putExtra("libroId", getIntent().getStringExtra("libroId"));
        startActivity(i);
        // Cerramos esta actividad para que el usuario no vuelva a ella al presionar Atrás
        finish();
    }
}
