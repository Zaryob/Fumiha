package io.github.zaryob.fumiha;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.TextView;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class FixtureReaderActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String result = "Reader could not read the document";
        Intent intent = getIntent();
        boolean sharing = Intent.ACTION_SEND.equals(intent.getAction());
        Uri uri = sharing ? sharedUri(intent) : intent.getData();
        String received = sharing ? "Share received " : "Reader received ";
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input != null) {
                String header = new String(input.readNBytes(4), StandardCharsets.US_ASCII);
                if (header.equals("%PDF")) result = received + "PDF";
                if (header.equals("PK\003\004")) result = received + "EPUB";
            }
        } catch (Exception ignored) {
            // The test requires the reader to open the URI with its own UID.
        }
        TextView text = new TextView(this);
        text.setText(result);
        text.setTextSize(24);
        text.setPadding(24, 72, 24, 24);
        setContentView(text);
    }

    @SuppressWarnings("deprecation")
    private static Uri sharedUri(Intent intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
        }
        return intent.getParcelableExtra(Intent.EXTRA_STREAM);
    }
}
