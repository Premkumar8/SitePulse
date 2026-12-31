package test.phoneapps;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

/** Shows what a UPI app would read, and then claims success. Moves no money. The app under test must not believe the claim. */
public class Pay extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Uri u = getIntent().getData();
        StringBuilder text = new StringBuilder("SIMULATED UPI APP\n");
        for (String name : new String[] {"pa", "pn", "am", "cu", "tn"}) {
            text.append(name).append('=').append(u.getQueryParameter(name)).append('\n');
            Log.i("PHONETEST", "upi " + name + "=" + u.getQueryParameter(name));
        }
        TextView view = new TextView(this);
        view.setTextSize(24);
        view.setText(text);
        setContentView(view);
        setResult(RESULT_OK, new Intent().putExtra("response", "Status=SUCCESS&txnId=SIMULATED").putExtra("Status", "SUCCESS"));
        view.postDelayed(this::finish, 6000);
    }
}
