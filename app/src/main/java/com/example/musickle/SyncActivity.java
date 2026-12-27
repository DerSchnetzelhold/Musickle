package com.example.musickle;

import android.content.Intent;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;

public class SyncActivity extends AppCompatActivity {
    private EditText etFolder;
    private CheckBox cbAuto, cbAll;
    private TextView tvLog, tvLocation;
    private MaterialButton btn;
    private boolean alive;
    private String treeUri = "";

    private final ActivityResultLauncher<Intent> picker =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
                Intent data = r.getData();
                if (data == null || data.getData() == null) return;
                Uri uri = data.getData();
                try {
                    getContentResolver().takePersistableUriPermission(uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                } catch (Exception e) {
                    Toast.makeText(this, Language.text(this, "Zugriff konnte nicht gespeichert werden"), Toast.LENGTH_LONG).show();
                    return;
                }
                // alte Freigabe freigeben
                if (!treeUri.isEmpty() && !treeUri.equals(uri.toString())) {
                    try {
                        getContentResolver().releasePersistableUriPermission(Uri.parse(treeUri),
                                Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                    } catch (Exception ignored) { }
                }
                treeUri = uri.toString();
                save();
                showLocation();
            });

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_sync);
        Language.localize(findViewById(android.R.id.content), this);
        Ui.animateScreenEnter(findViewById(android.R.id.content));
        etFolder = findViewById(R.id.etFolder);
        cbAuto = findViewById(R.id.cbAuto);
        cbAll = findViewById(R.id.cbAll);
        tvLog = findViewById(R.id.tvLog);
        tvLocation = findViewById(R.id.tvLocation);
        btn = findViewById(R.id.btnSyncNow);

        SyncSettings s = SyncSettings.load(this);
        treeUri = s.treeUri;
        etFolder.setText(s.folderName);
        cbAuto.setChecked(s.auto);
        cbAll.setChecked(s.uploadAll);
        showLocation();

        findViewById(R.id.btnPick).setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
            try {
                picker.launch(i);
            } catch (Exception e) {
                Toast.makeText(this, Language.text(this, "Kein Dateiauswahl-Dialog verfügbar"), Toast.LENGTH_LONG).show();
            }
        });
        btn.setOnClickListener(v -> syncNow());
        Ui.addPressFeedback(findViewById(R.id.btnPick));
        Ui.addPressFeedback(btn);
        if (SyncManager.isRunning()) { btn.setEnabled(false); log(Language.text(this, "Ein Sync läuft bereits …")); }
    }

    private void showLocation() {
        if (treeUri.isEmpty()) { tvLocation.setText(Language.text(this, "Noch kein Speicherort gewählt.")); return; }
        boolean granted = false;
        for (UriPermission p : getContentResolver().getPersistedUriPermissions()) {
            if (p.getUri().toString().equals(treeUri) && p.isReadPermission() && p.isWritePermission()) granted = true;
        }
        String name = null;
        try {
            Uri tree = Uri.parse(treeUri);
            Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            try (Cursor c = getContentResolver().query(doc,
                    new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
                if (c != null && c.moveToFirst()) name = c.getString(0);
            }
        } catch (Exception ignored) { }
        tvLocation.setText(Language.text(this, granted ? "✓ Speicherort: " : "⚠ Zugriff fehlt, bitte neu wählen: ")
                + (name != null ? name : treeUri));
    }

    private void save() {
        SyncSettings s = SyncSettings.load(this);
        s.treeUri = treeUri;
        String f = etFolder.getText().toString().replace("/", "").trim();
        s.folderName = f.isEmpty() ? SyncSettings.DEFAULT_FOLDER : f;
        s.auto = cbAuto.isChecked();
        s.uploadAll = cbAll.isChecked();
        s.save(this);
    }

    private void log(String line) { tvLog.append(line + "\n"); }

    private void syncNow() {
        save();
        if (!SyncSettings.load(this).configured()) {
            Toast.makeText(this, Language.text(this, "Bitte zuerst einen Speicherort wählen"), Toast.LENGTH_LONG).show();
            return;
        }
        if (!SyncManager.online(this)) {
            Toast.makeText(this, Language.text(this, "Keine Internetverbindung"), Toast.LENGTH_SHORT).show();
            return;
        }
        tvLog.setText("");
        btn.setEnabled(false);
        boolean started = SyncManager.start(this, new SyncManager.Callback() {
            @Override public void onLog(String line) { if (alive) log(line); }
            @Override public void onDone(boolean ok, boolean changed, String summary) {
                if (!alive) return;
                log("\n" + summary);
                btn.setEnabled(true);
            }
        });
        if (!started) log(Language.text(this, "Ein Sync läuft bereits …"));
    }

    @Override protected void onStart() { super.onStart(); alive = true; }

    @Override protected void onStop() {
        alive = false;
        save(); // Eingaben beim Verlassen speichern
        super.onStop();
    }
}
