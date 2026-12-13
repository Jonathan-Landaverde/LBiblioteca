package com.lecturabeta.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Clase obsoleta de la versión 1.0 (se conserva vacía solo para sobrescribir el archivo antiguo
 * del repositorio). El lector actual es {@link LectorActivity}. No está registrada en el manifiesto.
 */
public class EpubLectorActivity extends Activity {
    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        Intent i = new Intent(this, LectorActivity.class);
        i.putExtra("libroId", getIntent().getStringExtra("libroId"));
        startActivity(i);
        finish();
    }
}
