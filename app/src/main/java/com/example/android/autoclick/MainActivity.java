package com.example.android.autoclick;

import androidx.appcompat.app.AppCompatActivity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.widget.Button;
import android.widget.Toast;

public class MainActivity extends AppCompatActivity {
    private static final int OVERLAY_PERMISSION_REQUEST = 1234;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Button btnStart = findViewById(R.id.btnStart);
        Button btnSettings = findViewById(R.id.btnSettings); // NEW

        btnStart.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivityForResult(intent, OVERLAY_PERMISSION_REQUEST);
                Toast.makeText(this, "Please grant overlay permission", Toast.LENGTH_LONG).show();
            } else {
                // Stop any existing service first
                Intent stopIntent = new Intent(this, FloatingView.class);
                stopService(stopIntent);

                // Small delay to ensure cleanup
                new Handler().postDelayed(() -> {
                    Intent startIntent = new Intent(this, FloatingView.class);
                    startService(startIntent);
                    Toast.makeText(this, "Floating panel opened!", Toast.LENGTH_SHORT).show();
                }, 100);
            }
        });


        // NEW: Settings button
        btnSettings.setOnClickListener(v -> {
            Intent intent = new Intent(this, SettingsActivity.class);
            startActivity(intent);
        });
    }


    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == OVERLAY_PERMISSION_REQUEST) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Permission granted! Tap Start again.", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
