package test.phoneapps;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import java.util.ArrayList;

/** Answers with the sentence that the test script stored. An empty sentence means that the person cancelled. */
public class Speech extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Log.i("PHONETEST", "speech language=" + getIntent().getStringExtra("android.speech.extra.LANGUAGE"));
        String words = Settings.Global.getString(getContentResolver(), "phonetest_words");
        if (words == null || words.isEmpty()) { setResult(RESULT_CANCELED); finish(); return; }
        ArrayList<String> results = new ArrayList<>();
        results.add(words);
        setResult(RESULT_OK, new Intent().putStringArrayListExtra("android.speech.extra.RESULTS", results));
        finish();
    }
}
