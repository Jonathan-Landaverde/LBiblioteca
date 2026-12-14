package com.lecturabeta.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Pantalla obsoleta de la versión 1.0 que antes abría documentos PDF.
 *
 * Qué hace:
 * Se mantiene por compatibilidad con el repositorio antiguo y redirige de forma
 * inmediata a {@link LectorActivity}, que ahora maneja tanto EPUB como PDF.
 * No está registrada en el AndroidManifest.
 *
 * Qué necesita para funcionar:
 * Un Intent de entrada con el extra "libroId" (identificador del libro a abrir)
 * y la existencia de {@link LectorActivity} como destino.
 */
public class PdfLectorActivity extends Activity {

    /**
     * Qué hace:
     * Se ejecuta al crearse esta pantalla. Lee el extra "libroId" del Intent recibido,
     * lanza {@link LectorActivity} con ese mismo dato y finaliza esta actividad
     * para que desaparezca de la pila de pantallas.
     *
     * Qué necesita para funcionar:
     * - estado: Bundle con el estado guardado por Android al recrear la pantalla.
     * - getIntent(): el Intent de apertura que contiene el extra "libroId".
     */
    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        // Creamos el Intent para abrir el lector principal actual
        Intent i = new Intent(this, LectorActivity.class);
        // Copiamos el ID del libro para que el lector sepa qué archivo cargar
        i.putExtra("libroId", getIntent().getStringExtra("libroId"));
        startActivity(i);
        // Terminamos esta pantalla obsoleta para no dejarla en el historial
        finish();
    }
}
