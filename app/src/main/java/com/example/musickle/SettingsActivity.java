package com.example.musickle;

import android.os.Bundle;
import android.widget.CheckBox;
import android.widget.RadioGroup;
import androidx.appcompat.app.AppCompatActivity;

public class SettingsActivity extends AppCompatActivity {
    private String languageAtCreation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        languageAtCreation = Language.current(this);
        setContentView(R.layout.activity_settings);
        Language.localize(findViewById(android.R.id.content), this);
        Ui.animateScreenEnter(findViewById(android.R.id.content));
        findViewById(R.id.btnCloseSettings).setOnClickListener(v -> finish());
        Ui.addPressFeedback(findViewById(R.id.btnCloseSettings));

        CheckBox openVisualizer = findViewById(R.id.cbOpenVisualizerOnPlay);
        openVisualizer.setChecked(PlaybackSettings.openVisualizerOnPlay(this));
        openVisualizer.setOnCheckedChangeListener((button, checked) ->
                PlaybackSettings.setOpenVisualizerOnPlay(this, checked));

        RadioGroup options = findViewById(R.id.languageOptions);
        options.check("de".equals(languageAtCreation) ? R.id.languageGerman : R.id.languageEnglish);
        options.setOnCheckedChangeListener((group, checkedId) -> {
            String selected = checkedId == R.id.languageGerman ? "de" : "en";
            if (!selected.equals(Language.current(this))) {
                Language.set(this, selected);
                recreate();
            }
        });
    }
}
