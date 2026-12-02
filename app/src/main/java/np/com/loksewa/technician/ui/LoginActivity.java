package np.com.loksewa.technician.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.browser.customtabs.CustomTabsIntent;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import np.com.loksewa.technician.R;
import np.com.loksewa.technician.data.SupabaseAuthClient;

public class LoginActivity extends AppCompatActivity {
    public static final String EXTRA_FORCE_LOGIN = "force_login";

    private SupabaseAuthClient authClient;
    private final ExecutorService authExecutor = Executors.newSingleThreadExecutor();
    private boolean isSignUpMode = false;

    private TextView tabSignIn;
    private TextView tabSignUp;
    private TextInputLayout tilFullName;
    private TextInputEditText etFullName;
    private TextInputEditText etEmail;
    private TextInputEditText etPassword;
    private TextView tvAuthStatus;
    private LinearLayout layoutOtpVerify;
    private EditText etOtpCode;
    private MaterialButton btnPrimaryAuth;
    private MaterialButton btnContinueGoogle;
    private ProgressBar pbAuthLoading;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        np.com.loksewa.technician.data.ThemePrefs.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        authClient = new SupabaseAuthClient(this);

        boolean forceLogin = getIntent().getBooleanExtra(EXTRA_FORCE_LOGIN, false);
        Uri callbackUri = getIntent().getData();

        // Route straight to Dashboard if user already has an active session or chose Guest mode
        if (!forceLogin && callbackUri == null && (authClient.isLoggedIn() || authClient.isGuestMode())) {
            openDashboardAndFinish();
            return;
        }

        setContentView(R.layout.activity_login);

        tabSignIn = findViewById(R.id.tabSignIn);
        tabSignUp = findViewById(R.id.tabSignUp);
        tilFullName = findViewById(R.id.tilFullName);
        etFullName = findViewById(R.id.etFullName);
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        tvAuthStatus = findViewById(R.id.tvAuthStatus);
        layoutOtpVerify = findViewById(R.id.layoutOtpVerify);
        etOtpCode = findViewById(R.id.etOtpCode);
        btnPrimaryAuth = findViewById(R.id.btnPrimaryAuth);
        btnContinueGoogle = findViewById(R.id.btnContinueGoogle);
        pbAuthLoading = findViewById(R.id.pbAuthLoading);

        tabSignIn.setOnClickListener(v -> switchMode(false));
        tabSignUp.setOnClickListener(v -> switchMode(true));

        btnPrimaryAuth.setOnClickListener(v -> submitEmailAuth());
        findViewById(R.id.btnVerifyOtp).setOnClickListener(v -> submitOtpVerification());
        btnContinueGoogle.setOnClickListener(v -> startGoogleSignIn());

        findViewById(R.id.btnContinueGuest).setOnClickListener(v -> {
            authClient.setGuestMode(true);
            openDashboardAndFinish();
        });

        if (callbackUri != null && "loksewa".equals(callbackUri.getScheme())) {
            processOAuthCallback(callbackUri);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        Uri data = intent.getData();
        if (data != null && "loksewa".equals(data.getScheme())) {
            processOAuthCallback(data);
        }
    }

    private void switchMode(boolean signUp) {
        isSignUpMode = signUp;
        tvAuthStatus.setVisibility(View.GONE);
        layoutOtpVerify.setVisibility(View.GONE);

        if (signUp) {
            tabSignUp.setBackgroundResource(R.drawable.bg_segmented_active);
            tabSignUp.setTextColor(getColor(R.color.white));
            tabSignIn.setBackgroundResource(0);
            tabSignIn.setTextColor(getColor(R.color.text_muted));
            tilFullName.setVisibility(View.VISIBLE);
            btnPrimaryAuth.setText("Create Account");
        } else {
            tabSignIn.setBackgroundResource(R.drawable.bg_segmented_active);
            tabSignIn.setTextColor(getColor(R.color.white));
            tabSignUp.setBackgroundResource(0);
            tabSignUp.setTextColor(getColor(R.color.text_muted));
            tilFullName.setVisibility(View.GONE);
            btnPrimaryAuth.setText("Sign In");
        }
    }

    private void submitEmailAuth() {
        String fullName = etFullName.getText() != null ? etFullName.getText().toString().trim() : "";
        String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
        String password = etPassword.getText() != null ? etPassword.getText().toString() : "";

        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            showStatusMessage("Please enter a valid email / Gmail address.", true);
            return;
        }
        if (password.length() < 6) {
            showStatusMessage("Password must be at least 6 characters.", true);
            return;
        }

        setLoading(true);
        authExecutor.execute(() -> {
            try {
                SupabaseAuthClient.AuthResult res = isSignUpMode
                        ? authClient.signUpWithEmail(fullName, email, password)
                        : authClient.signInWithPassword(email, password);

                runOnUiThread(() -> {
                    setLoading(false);
                    if (res.status == SupabaseAuthClient.Status.AUTHENTICATED) {
                        Toast.makeText(this, res.message, Toast.LENGTH_SHORT).show();
                        openDashboardAndFinish();
                    } else {
                        showStatusMessage(res.message, false);
                        layoutOtpVerify.setVisibility(View.VISIBLE);
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setLoading(false);
                    showStatusMessage(e.getMessage(), true);
                });
            }
        });
    }

    private void submitOtpVerification() {
        String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
        String code = etOtpCode.getText() != null ? etOtpCode.getText().toString().trim() : "";
        if (code.length() < 6) {
            showStatusMessage("Enter the 6-digit verification code sent to your email.", true);
            return;
        }

        setLoading(true);
        authExecutor.execute(() -> {
            try {
                SupabaseAuthClient.AuthResult res = authClient.verifyEmailOtp(email, code);
                runOnUiThread(() -> {
                    setLoading(false);
                    Toast.makeText(this, res.message, Toast.LENGTH_SHORT).show();
                    openDashboardAndFinish();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setLoading(false);
                    showStatusMessage(e.getMessage(), true);
                });
            }
        });
    }

    private void startGoogleSignIn() {
        setLoading(true);
        authExecutor.execute(() -> {
            boolean enabled = authClient.isGoogleProviderEnabled();
            if (!enabled) {
                runOnUiThread(() -> {
                    setLoading(false);
                    showGoogleSetupDialog();
                });
                return;
            }

            try {
                Uri oauthUri = authClient.buildGoogleOAuthUri();
                runOnUiThread(() -> {
                    setLoading(false);
                    CustomTabsIntent customTabsIntent = new CustomTabsIntent.Builder()
                            .setShowTitle(true)
                            .build();
                    customTabsIntent.launchUrl(this, oauthUri);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setLoading(false);
                    showStatusMessage("Google OAuth error: " + e.getMessage(), true);
                });
            }
        });
    }

    private void showGoogleSetupDialog() {
        String callbackUrl = authClient.getSupabaseDashboardCallbackUrl();
        String msg = "Google OAuth PKCE + Deep Link (`loksewa://auth/callback`) is fully wired in this app!\n\n"
                + "To activate one-tap Google Sign-In in Supabase Dashboard:\n"
                + "1. In Google Cloud Console → Credentials → Create OAuth 2.0 Web Client ID & paste Authorized Redirect URI:\n"
                + callbackUrl + "\n\n"
                + "2. In Supabase Dashboard → Authentication → Providers → Google: toggle ON and paste your Google Client ID & Secret.\n\n"
                + "3. In Supabase → Authentication → URL Configuration → Redirect URLs: add `loksewa://auth/callback`.\n\n"
                + "Meanwhile, you can sign up or sign in right now using any @gmail.com address & password above!";

        new AlertDialog.Builder(this)
                .setTitle("Enable Google Provider in Supabase")
                .setMessage(msg)
                .setPositiveButton("Copy Callback URL", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Supabase Callback", callbackUrl));
                        Toast.makeText(this, "Copied: " + callbackUrl, Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Got It", null)
                .show();
    }

    private void processOAuthCallback(Uri uri) {
        setLoading(true);
        showStatusMessage("Completing Google Sign-In...", false);
        authExecutor.execute(() -> {
            try {
                SupabaseAuthClient.AuthResult res = authClient.handleOAuthDeepLink(uri);
                runOnUiThread(() -> {
                    setLoading(false);
                    Toast.makeText(this, res.message, Toast.LENGTH_SHORT).show();
                    openDashboardAndFinish();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setLoading(false);
                    showStatusMessage("Google Sign-In failed: " + e.getMessage(), true);
                });
            }
        });
    }

    private void setLoading(boolean loading) {
        pbAuthLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnPrimaryAuth.setEnabled(!loading);
        btnContinueGoogle.setEnabled(!loading);
    }

    private void showStatusMessage(String msg, boolean isError) {
        tvAuthStatus.setVisibility(View.VISIBLE);
        tvAuthStatus.setText(msg);
        tvAuthStatus.setBackgroundColor(getColor(isError ? R.color.crimson_light : R.color.indigo_light));
        tvAuthStatus.setTextColor(getColor(isError ? R.color.crimson_dark : R.color.royal_blue_dark));
    }

    private void openDashboardAndFinish() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onDestroy() {
        authExecutor.shutdownNow();
        super.onDestroy();
    }
}
