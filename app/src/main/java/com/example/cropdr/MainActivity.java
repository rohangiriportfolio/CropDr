package com.example.cropdr;

import android.Manifest;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.StyleSpan;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.AnimatorSet;

import androidx.cardview.widget.CardView;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    private static final String[] CAMERA_PERMISSIONS = {Manifest.permission.CAMERA};
    private static final String[] GALLERY_PERMISSIONS = {Manifest.permission.READ_EXTERNAL_STORAGE};
    private static final int PREVIEW_SIZE = 280;

    private DiseaseDetector diseaseDetector;
    private String[] classLabels;

    // CROP SELECTION
    private int selectedCropIndex = 0;
    private String[] cropIds = {"btnRice", "btnPotato", "btnTomato", "btnOnion", "btnChili", "btnCauliflower",
            "btnCabbage", "btnSugarcane", "btnPumpkin"};
    private String[] cropNames = {"paddy", "potato", "tomato", "onion", "chili", "cauliflower",
            "cabbage", "sugarcane", "pumpkin"};

    private ImageView imageView;
    private TextView tvResult;
    private LinearLayout btnCapture, btnGallery, btnConfirm, btnRetake;
    private LinearLayout confirmLayout;
    private LinearLayout background;
    private LinearLayout imageContainer;
    private Bitmap capturedBitmap;
    private Bitmap originalBitmap;
    private Bitmap fullscreenBitmap;
    private String currentPhotoPath;
    private Uri galleryImageUri;

    private ImageView btnHome, btnGuide, btnSupport;
    private static final int GREEN_TINT = Color.parseColor("#12A54A");
    private static final int LIGHT_GREEN = Color.parseColor("#E8F7EE");
    private static final int GRAY_TINT = Color.parseColor("#7C807D");

    private Dialog guideDialog;
    private Dialog infoDialog;
    private Dialog supportDialog;

    // ---------- GUIDE STEPS DATA ----------
    private int currentStep = 0;

    private static class GuideStep {
        String title;
        String description;
        GuideStep(String t, String d) {
            title = t;
            description = d;
        }
    }

    private final GuideStep[] GUIDE_STEPS = new GuideStep[]{
            new GuideStep(
                    "Welcome to CropDr.",
                    "This quick guide will show you how to capture a sample, run diagnosis, and review the AI action plan."
            ),
            new GuideStep(
                    "1. Select Crop & Capture",
                    "Choose your crop first, then use 'Camera' or 'Gallery' to take a photo of affected leaves."
            ),
            new GuideStep(
                    "2. Initiate Diagnosis",
                    "Tap 'Diagnosis'. Our BioScan AI model will analyze the image against known plant pathologies."
            ),
            new GuideStep(
                    "3. Review Action Plan",
                    "Receive a detailed diagnosis, severity assessment, and treatment plan from the AI."
            ),
            new GuideStep(
                    "Guide Complete!",
                    "You're ready to start protecting your farm!"
            )
    };

    // ---------- ACTIVITY RESULT LAUNCHERS ----------
    private final ActivityResultLauncher<Intent> cameraLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    this::handleImageResult);

    private final ActivityResultLauncher<Intent> galleryLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    this::handleImageResult);

    private final ActivityResultLauncher<String[]> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),
                    this::onCameraPermissionsResult);

    private final ActivityResultLauncher<String[]> galleryPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),
                    this::onGalleryPermissionsResult);

    // ---------- LIFECYCLE ----------
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initViews();
        initBottomNav();
        setupCropButtons(); // Setup crop selection
        setupClickListeners();
        disableCaptureButtons();

        tvResult.setText("Tap any crop to start analysis");
        TextView selectCropText = findViewById(R.id.select_crop);
        if (selectCropText != null) {
            selectCropText.setText("Select a Crop");
        }
    }

    private void disableCaptureButtons() {
        if (btnCapture != null) {
            btnCapture.setAlpha(0.5f);
        }
        if (btnGallery != null) {
            btnGallery.setAlpha(0.5f);
        }
    }

    private void enableCaptureButtons() {
        if (btnCapture != null) {
            btnCapture.setAlpha(1f);
        }
        if (btnGallery != null) {
            btnGallery.setAlpha(1f);
        }
    }



    // ---------- INIT UI ----------
    private void initViews() {
        imageView = findViewById(R.id.imageView);
        imageContainer = findViewById(R.id.imageContainer);
        background = findViewById(R.id.background);
        tvResult = findViewById(R.id.tvResult);
        btnCapture = findViewById(R.id.btnCapture);
        btnGallery = findViewById(R.id.btnGallery);
        btnConfirm = findViewById(R.id.btnConfirm);
        btnRetake = findViewById(R.id.btnRetake);
        confirmLayout = findViewById(R.id.confirmLayout);
        imageContainer.setVisibility(View.GONE);
    }

    private void setupCropButtons() {
        // Setup all crop ImageView buttons (works with your exact layout)
        for (String id : cropIds) {
            int resId = getResources().getIdentifier(id, "id", getPackageName());
            ImageView cropBtn = findViewById(resId);
            if (cropBtn != null) {
                // Enable outline clipping for circular effect (if background is oval)
                cropBtn.setClipToOutline(true);
                final int index = getCropIndex(id);
                cropBtn.setOnClickListener(v -> selectCrop(index));
            }
        }
    }

    private int getCropIndex(String cropId) {
        for (int i = 0; i < cropIds.length; i++) {
            if (cropIds[i].equals(cropId)) return i;
        }
        return 0;
    }

    private void selectCrop(int index) {
        selectedCropIndex = index;
        updateCropButtonSelection(index);
        loadCropSpecificModel();
        enableCaptureButtons();
    }

    private void updateCropButtonSelection(int activeIndex) {
        for (int i = 0; i < cropIds.length; i++) {
            int resId = getResources().getIdentifier(cropIds[i], "id", getPackageName());
            ImageView cropBtn = findViewById(resId);
            if (cropBtn != null) {
                if (i == activeIndex) {
                    // ✅ ACTIVE: Heavy blur + MINIMAL zoom
                    cropBtn.setBackgroundTintList(ColorStateList.valueOf(GREEN_TINT));
                    cropBtn.setImageTintList(null);

                    cropBtn.animate()
                            .scaleX(1.07f)
                            .scaleY(1.07f)
                            .alpha(0.5f)
                            .setDuration(300)
                            .start();

                    tvResult.setText(cropNames[i] + " selected ✓\nTap Camera or Gallery to analyze " + cropNames[i].toLowerCase() + " leaf disease");
                } else {
                    cropBtn.setBackgroundTintList(ColorStateList.valueOf(LIGHT_GREEN));
                    cropBtn.setImageTintList(null);

                    cropBtn.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(1f)
                            .setDuration(250)
                            .start();
                }
            }
        }
        // Modern way - FIRST LETTER BOLD (API 24+ compatible)
        TextView selectCropText = findViewById(R.id.select_crop);
        if (selectCropText != null) {
            String cropName = cropNames[activeIndex];
            String displayText = cropName.substring(0, 1).toUpperCase() +
                    (cropName.length() > 1 ? cropName.substring(1) : "") + " selected!";

            SpannableString spannable = new SpannableString(displayText);
            spannable.setSpan(new StyleSpan(Typeface.BOLD), 0, 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

            selectCropText.setText(spannable);
        }



        // Keep existing tvResult update
        tvResult.setText("Tap Camera or Gallery to analyze " + cropNames[activeIndex].toLowerCase() + " leaf disease");
    }


    // ---------- CROP-SPECIFIC MODEL LOADING ----------
    private void loadCropSpecificModel() {
        if (diseaseDetector != null) {
            diseaseDetector.close();
        }

        String modelFile = cropNames[selectedCropIndex].toLowerCase() + ".tflite";
        String labelsFile = cropNames[selectedCropIndex].toLowerCase() + ".txt";

        try {
            diseaseDetector = new DiseaseDetector(this, modelFile);
            loadClassLabels(labelsFile);
        } catch (Exception e) {
            Toast.makeText(this, "Model not found for " + cropNames[selectedCropIndex] + ". Using default.", Toast.LENGTH_SHORT).show();
        }
    }


    private void loadClassLabels(String labelsFile) {
        try {
            AssetManager assetManager = getAssets();
            java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(assetManager.open(labelsFile)));
            List<String> labels = new ArrayList<>();
            String line;
            while ((line = reader.readLine()) != null) {
                labels.add(line.trim());
            }
            reader.close();
            classLabels = labels.toArray(new String[0]);
        } catch (IOException e) {
            Toast.makeText(this, labelsFile + " not found!", Toast.LENGTH_SHORT).show();
            classLabels = new String[0];
        }
    }

    private void initBottomNav() {
        btnHome = findViewById(R.id.btnHome);
        btnGuide = findViewById(R.id.btnGuide);
        btnSupport = findViewById(R.id.btnSupport);

        if (btnHome != null) {
            btnHome.setBackgroundTintList(ColorStateList.valueOf(GREEN_TINT));
            btnHome.setOnClickListener(v -> {
                setBottomNavActive(btnHome);
                resetScreen();
            });
        }

        if (btnGuide != null) {
            btnGuide.setOnClickListener(v -> {
                setBottomNavActive(btnGuide);
                showGuideDialog();
            });
        }

        if (btnSupport != null) {
            btnSupport.setOnClickListener(v -> {
                setBottomNavActive(btnSupport);
                showSupportDialog();
            });
        }
    }

    private void setupClickListeners() {
        View btnInfo = findViewById(R.id.btnInfo);
        if (btnInfo != null) {
            btnInfo.setOnClickListener(v -> showInfoDialog());
        }

        // ✅ CROP CHECK BEFORE ANY ACTION
        if (btnCapture != null) {
            btnCapture.setOnClickListener(v -> {
                if (selectedCropIndex == 0 && diseaseDetector == null) {
                    Toast.makeText(this, "Select a crop first!", Toast.LENGTH_SHORT).show();
                    return;
                }
                checkCameraPermission();
            });
        }

        if (btnGallery != null) {
            btnGallery.setOnClickListener(v -> {
                if (selectedCropIndex == 0 && diseaseDetector == null) {
                    Toast.makeText(this, "Select a crop first!", Toast.LENGTH_SHORT).show();
                    return;
                }
                checkGalleryPermission();
            });
        }

        if (btnConfirm != null) btnConfirm.setOnClickListener(v -> diagnoseImage());
        if (btnRetake != null) btnRetake.setOnClickListener(v -> resetScreen());
    }


    // ---------- BOTTOM NAV ----------
    private void setBottomNavActive(ImageView activeButton) {
        if (btnHome != null) {
            btnHome.setBackgroundTintList(ColorStateList.valueOf(GRAY_TINT));
            btnHome.setImageTintList(ColorStateList.valueOf(GRAY_TINT));
        }
        if (btnGuide != null) {
            btnGuide.setBackgroundTintList(ColorStateList.valueOf(GRAY_TINT));
            btnGuide.setImageTintList(ColorStateList.valueOf(GRAY_TINT));
        }
        if (btnSupport != null) {
            btnSupport.setBackgroundTintList(ColorStateList.valueOf(GRAY_TINT));
            btnSupport.setImageTintList(ColorStateList.valueOf(GRAY_TINT));
        }

        if (activeButton != null) {
            activeButton.setBackgroundTintList(ColorStateList.valueOf(GREEN_TINT));
            activeButton.setImageTintList(ColorStateList.valueOf(GREEN_TINT));
        }
    }

    // ---------- PERMISSIONS ----------
    private void checkCameraPermission() {
        // ✅ No crop check here - already handled in click listener
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            launchCamera();
        } else {
            cameraPermissionLauncher.launch(CAMERA_PERMISSIONS);
        }
    }

    private void checkGalleryPermission() {
        // ✅ No crop check here - already handled in click listener
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
            galleryPermissionLauncher.launch(GALLERY_PERMISSIONS);
        } else {
            openGallery();
        }
    }


    // ---------- IMAGE PICK / CAPTURE ----------
    private void openGallery() {
        Intent galleryIntent = new Intent(Intent.ACTION_PICK);
        galleryIntent.setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*");
        galleryLauncher.launch(galleryIntent);
    }

    private void launchCamera() {
        Intent takePictureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if (takePictureIntent.resolveActivity(getPackageManager()) != null) {
            try {
                File photoFile = createImageFile();
                if (photoFile != null) {
                    Uri photoURI = FileProvider.getUriForFile(
                            this,
                            getPackageName() + ".fileprovider",
                            photoFile
                    );
                    takePictureIntent.putExtra(MediaStore.EXTRA_OUTPUT, photoURI);
                    cameraLauncher.launch(takePictureIntent);
                } else {
                    Toast.makeText(this, "Failed to create photo file", Toast.LENGTH_SHORT).show();
                }
            } catch (Exception ex) {
                Toast.makeText(this, "Camera launch error: " + ex.getMessage(), Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(this, "No camera app available", Toast.LENGTH_SHORT).show();
        }
    }

    private File createImageFile() {
        try {
            String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            String imageFileName = "CROPDR_" + cropNames[selectedCropIndex] + "_" + timeStamp + "_";
            File storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);

            if (storageDir == null) {
                Toast.makeText(this, "Storage directory unavailable", Toast.LENGTH_SHORT).show();
                return null;
            }

            File image = File.createTempFile(imageFileName, ".jpg", storageDir);
            currentPhotoPath = image.getAbsolutePath();
            return image;
        } catch (IOException ex) {
            Toast.makeText(this, "File creation failed: " + ex.getMessage(), Toast.LENGTH_SHORT).show();
            return null;
        }
    }

    private void handleImageResult(ActivityResult result) {
        if (result.getResultCode() == RESULT_OK) {
            try {
                Bitmap bitmap = null;
                if (currentPhotoPath != null && !currentPhotoPath.isEmpty()) {
                    bitmap = BitmapFactory.decodeFile(currentPhotoPath);
                    galleryImageUri = null;
                    currentPhotoPath = null;
                } else if (result.getData() != null) {
                    galleryImageUri = result.getData().getData();
                    InputStream imageStream = getContentResolver().openInputStream(galleryImageUri);
                    bitmap = BitmapFactory.decodeStream(imageStream);
                    if (imageStream != null) imageStream.close();
                }

                if (bitmap != null) {
                    originalBitmap = bitmap;
                    capturedBitmap = createSquarePreviewBitmap(originalBitmap);
                    if (capturedBitmap != null) {
                        background.setVisibility(View.GONE);
                        imageContainer.setVisibility(View.VISIBLE);
                        imageView.setImageBitmap(capturedBitmap);
                        imageView.setOnClickListener(v -> showOriginalImage());
                        showConfirmLayout();

                        String source = galleryImageUri == null ? "Camera" : "Gallery";
                        Toast.makeText(this, cropNames[selectedCropIndex] + " image from " + source + " loaded ✓", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Failed to create preview", Toast.LENGTH_SHORT).show();
                    }
                } else {
                    Toast.makeText(this, "Failed to load image", Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) {
                Toast.makeText(this, "Load error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    // ---------- AI DIAGNOSIS ----------
    private void diagnoseImage() {
        if (capturedBitmap == null || diseaseDetector == null) {
            Toast.makeText(this, "Please select " + cropNames[selectedCropIndex] + " crop and capture image first", Toast.LENGTH_SHORT).show();
            return;
        }

        final CardView cardView = findViewById(R.id.cardImageContainer);
        final ImageView imageView = findViewById(R.id.imageView);
        btnConfirm.setEnabled(false);
        tvResult.setText("🔍 Analyzing " + cropNames[selectedCropIndex] + " leaf...");

        // 🔥 PHASE 1: Card pulse + glow
        cardView.animate()
                .scaleX(1.08f).scaleY(1.08f)
                .alpha(0.85f)
                .setDuration(600)
                .start();

        // 🔥 PHASE 2: STARFIELD SCAN
        showStarScan(imageView, cardView);
    }

    private void showStarScan(ImageView imageView, CardView cardView) {
        ViewGroup parent = (ViewGroup) imageView.getParent();

        View scanOverlay = new View(this);
        scanOverlay.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scanOverlay.setBackgroundColor(Color.TRANSPARENT);
        parent.addView(scanOverlay);

        ObjectAnimator cyanWave = ObjectAnimator.ofArgb(scanOverlay, "backgroundColor",
                Color.argb(0, 0, 255, 200), Color.argb(90, 0, 150, 255), Color.argb(30, 0, 120, 220));
        cyanWave.setDuration(900);

        ObjectAnimator blueWave = ObjectAnimator.ofArgb(scanOverlay, "backgroundColor",
                Color.argb(0, 50, 100, 200), Color.argb(110, 30, 80, 255), Color.argb(20, 20, 70, 230));
        blueWave.setDuration(900);
        blueWave.setStartDelay(500);

        ObjectAnimator purpleWave = ObjectAnimator.ofArgb(scanOverlay, "backgroundColor",
                Color.argb(0, 100, 50, 200), Color.argb(100, 120, 60, 255), Color.argb(0, 90, 40, 220));
        purpleWave.setDuration(900);
        purpleWave.setStartDelay(1000);

        AnimatorSet colorWaves = new AnimatorSet();
        colorWaves.playTogether(cyanWave, blueWave, purpleWave);

        ObjectAnimator scanWave = ObjectAnimator.ofFloat(imageView, "alpha",
                1f, 0.65f, 0.35f, 0.7f, 0.45f, 1f);
        scanWave.setDuration(2500);

        AnimatorSet fullScan = new AnimatorSet();
        fullScan.playTogether(colorWaves, scanWave);
        fullScan.setDuration(3000);

        fullScan.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                parent.removeView(scanOverlay);
                cardView.animate()
                        .scaleX(1f).scaleY(1f).alpha(1f)
                        .setDuration(400)
                        .setListener(new AnimatorListenerAdapter() {
                            @Override
                            public void onAnimationEnd(Animator animation) {
                                tvResult.setText("✅ " + cropNames[selectedCropIndex] + " analysis complete!");
                                runAIProcessing();
                            }
                        }).start();
            }
        });

        fullScan.start();
    }

    private void runAIProcessing() {
        new Thread(() -> {
            try {
                Map<String, Float> results = diseaseDetector.detect(capturedBitmap);
                runOnUiThread(() -> {
                    displayTopPrediction(results);
                    btnConfirm.setEnabled(true);
                });
            } catch (final Exception e) {
                runOnUiThread(() -> {
                    Toast.makeText(MainActivity.this, "AI Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    tvResult.setText("Analysis failed for " + cropNames[selectedCropIndex]);
                    btnConfirm.setEnabled(true);
                });
            }
        }).start();
    }

    private void displayTopPrediction(Map<String, Float> rawResults) {
        List<Map.Entry<Integer, Float>> indexedResults = new ArrayList<>();
        for (Map.Entry<String, Float> entry : rawResults.entrySet()) {
            int classIndex = Integer.parseInt(entry.getKey().replace("Class_", ""));
            indexedResults.add(new AbstractMap.SimpleEntry<>(classIndex, entry.getValue()));
        }
        indexedResults.sort((a, b) -> Float.compare(b.getValue(), a.getValue()));

        if (indexedResults.isEmpty()) {
            tvResult.setText(cropNames[selectedCropIndex] + ": No diseases detected");
            tvResult.setTextColor(Color.parseColor("#4CAF50"));
            return;
        }

        Map.Entry<Integer, Float> topPrediction = indexedResults.get(0);
        String diseaseName = classLabels.length > topPrediction.getKey() ? classLabels[topPrediction.getKey()] : "Unknown Disease";
        float accuracy = topPrediction.getValue() * 100f;

        // ✅ Clean output - just disease name + confidence
        String output = String.format(Locale.US,
                "%s Leaf\nAccuracy: %.1f%%",
                diseaseName, accuracy);

        tvResult.setText(output);
        tvResult.setTextColor(Color.parseColor("#4CAF50"));
    }


    // ---------- PERMISSION CALLBACKS ----------
    private void onCameraPermissionsResult(Map<String, Boolean> permissions) {
        if (Boolean.TRUE.equals(permissions.get(Manifest.permission.CAMERA))) {
            launchCamera();
        } else {
            Toast.makeText(this, "Camera permission denied", Toast.LENGTH_LONG).show();
        }
    }

    private void onGalleryPermissionsResult(Map<String, Boolean> permissions) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                Boolean.TRUE.equals(permissions.get(Manifest.permission.READ_EXTERNAL_STORAGE))) {
            openGallery();
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            openGallery();
        } else {
            Toast.makeText(this, "Storage permission denied", Toast.LENGTH_LONG).show();
        }
    }

    // ---------- DIALOGS ----------
    private void showSupportDialog() {
        if (supportDialog != null && supportDialog.isShowing()) return;

        supportDialog = new Dialog(this);
        supportDialog.setContentView(R.layout.dialog_support);
        if (supportDialog.getWindow() != null) {
            supportDialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            supportDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        supportDialog.setCancelable(true);

        LinearLayout btnWhatsApp = supportDialog.findViewById(R.id.btnWhatsApp);
        if (btnWhatsApp != null) {
            btnWhatsApp.setOnClickListener(v -> openWhatsAppGroup());
        }

        LinearLayout btnEmail = supportDialog.findViewById(R.id.btnEmail);
        if (btnEmail != null) {
            btnEmail.setOnClickListener(v -> openEmail());
        }

        supportDialog.setOnDismissListener(dialog -> {
            setBottomNavActive(btnHome);
        });

        supportDialog.show();
    }

    private void openWhatsAppGroup() {
        try {
            String groupLink = "https://chat.whatsapp.com/CkF4ct2aalaECNuidPqO4y";
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setData(Uri.parse(groupLink));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "WhatsApp not installed", Toast.LENGTH_SHORT).show();
        }
    }

    private void openEmail() {
        try {
            Intent emailIntent = new Intent(Intent.ACTION_SENDTO);
            emailIntent.setData(Uri.parse("mailto:support.cropdr@gmail.com"));
            emailIntent.putExtra(Intent.EXTRA_SUBJECT, "CropDr - " + cropNames[selectedCropIndex] + " Issue");
            emailIntent.putExtra(Intent.EXTRA_TEXT, "Crop: " + cropNames[selectedCropIndex] + "\nIssue: [describe]");
            startActivity(Intent.createChooser(emailIntent, "Send Email"));
        } catch (Exception e) {
            Toast.makeText(this, "No email app found", Toast.LENGTH_SHORT).show();
        }
    }

    private void showInfoDialog() {
        if (infoDialog != null && infoDialog.isShowing()) return;
        infoDialog = new Dialog(this);
        infoDialog.setContentView(R.layout.dialog_info);
        if (infoDialog.getWindow() != null) {
            infoDialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            infoDialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        }
        infoDialog.setCancelable(true);
        infoDialog.show();
    }

    private void showGuideDialog() {
        if (guideDialog != null && guideDialog.isShowing()) return;

        guideDialog = new Dialog(this);
        guideDialog.setContentView(R.layout.dialog_guide);
        if (guideDialog.getWindow() != null) {
            guideDialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            guideDialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        }
        guideDialog.setCancelable(false);
        guideDialog.setCanceledOnTouchOutside(false);

        currentStep = 0;
        setupGuideButtons();
        updateGuideUI();

        guideDialog.setOnDismissListener(dialog -> setBottomNavActive(btnHome));
        guideDialog.show();
    }

    private void setupGuideButtons() {
        if (guideDialog == null) return;

        TextView btnSkip = guideDialog.findViewById(R.id.btnSkip);
        Button btnBack = guideDialog.findViewById(R.id.btnBack);
        Button btnNext = guideDialog.findViewById(R.id.btnNext);

        if (btnSkip != null) {
            btnSkip.setOnClickListener(v -> guideDialog.dismiss());
        }

        if (btnBack != null) {
            btnBack.setOnClickListener(v -> {
                if (currentStep > 0) {
                    currentStep--;
                    updateGuideUI();
                }
            });
        }

        if (btnNext != null) {
            btnNext.setOnClickListener(v -> {
                if (currentStep < GUIDE_STEPS.length - 1) {
                    currentStep++;
                    updateGuideUI();
                } else {
                    guideDialog.dismiss();
                }
            });
        }
    }

    private void updateGuideUI() {
        if (guideDialog == null) return;

        TextView tvTitle = guideDialog.findViewById(R.id.tvGuideStepTitle);
        TextView tvDesc = guideDialog.findViewById(R.id.tvGuideStepDescription);
        ImageView imgIcon = guideDialog.findViewById(R.id.imgGuideIcon);

        View dot1 = guideDialog.findViewById(R.id.dot1);
        View dot2 = guideDialog.findViewById(R.id.dot2);
        View dot3 = guideDialog.findViewById(R.id.dot3);
        View dot4 = guideDialog.findViewById(R.id.dot4);
        View dot5 = guideDialog.findViewById(R.id.dot5);

        TextView btnSkip = guideDialog.findViewById(R.id.btnSkip);
        Button btnBack = guideDialog.findViewById(R.id.btnBack);
        Button btnNext = guideDialog.findViewById(R.id.btnNext);

        GuideStep step = GUIDE_STEPS[currentStep];
        if (tvTitle != null) tvTitle.setText(step.title);
        if (tvDesc != null) tvDesc.setText(step.description);

        if (imgIcon != null) {
            switch (currentStep) {
                case 0: imgIcon.setImageResource(R.drawable.ic_leaf); break;
                case 1: imgIcon.setImageResource(R.drawable.ic_camera); break;
                case 2: imgIcon.setImageResource(R.drawable.ic_diagnose); break;
                case 3: imgIcon.setImageResource(R.drawable.ic_microscope); break;
                case 4: imgIcon.setImageResource(R.drawable.ic_tick); break;
            }
            imgIcon.requestLayout();
        }

        View[] dots = {dot1, dot2, dot3, dot4, dot5};
        int normalSize = (int) (getResources().getDisplayMetrics().density * 8 + 0.5f);
        int activeWidth = (int) (getResources().getDisplayMetrics().density * 16 + 0.5f);

        for (int i = 0; i < dots.length; i++) {
            if (dots[i] == null) continue;
            dots[i].setBackgroundResource(i == currentStep ? R.drawable.guide_dot_active : R.drawable.guide_dot_inactive);
            ViewGroup.LayoutParams params = dots[i].getLayoutParams();
            params.width = i == currentStep ? activeWidth : normalSize;
            params.height = normalSize;
            dots[i].setLayoutParams(params);
            dots[i].requestLayout();
        }

        if (btnBack != null) btnBack.setVisibility(currentStep == 0 ? View.INVISIBLE : View.VISIBLE);
        if (btnNext != null) btnNext.setText(currentStep == GUIDE_STEPS.length - 1 ? "✓ Finish" : "Next ▶");
        if (btnSkip != null) btnSkip.setVisibility(currentStep == GUIDE_STEPS.length - 1 ? View.INVISIBLE : View.VISIBLE);
    }

    // ---------- IMAGE HELPERS ----------
    private Bitmap createSquarePreviewBitmap(Bitmap source) {
        if (source == null) return null;
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        int startX = 0, startY = 0;
        int cropSize;
        if (sourceWidth > sourceHeight) {
            cropSize = sourceHeight;
            startX = (sourceWidth - sourceHeight) / 2;
        } else {
            cropSize = sourceWidth;
            startY = (sourceHeight - sourceWidth) / 2;
        }
        Bitmap squareBitmap = Bitmap.createBitmap(source, startX, startY, cropSize, cropSize);
        Bitmap scaledBitmap = Bitmap.createScaledBitmap(squareBitmap, PREVIEW_SIZE, PREVIEW_SIZE, true);
        if (squareBitmap != scaledBitmap) squareBitmap.recycle();
        return scaledBitmap;
    }

    private void showOriginalImage() {
        try {
            Bitmap tempBitmap = galleryImageUri != null ?
                    BitmapFactory.decodeStream(getContentResolver().openInputStream(galleryImageUri)) : originalBitmap;

            if (tempBitmap == null || tempBitmap.isRecycled()) {
                Toast.makeText(this, "Cannot load fullscreen image", Toast.LENGTH_SHORT).show();
                return;
            }

            int screenWidth = getResources().getDisplayMetrics().widthPixels;
            int screenHeight = getResources().getDisplayMetrics().heightPixels;
            float scale = Math.min((float)screenWidth / tempBitmap.getWidth(), (float)screenHeight / tempBitmap.getHeight());
            int scaledWidth = Math.round(tempBitmap.getWidth() * scale);
            int scaledHeight = Math.round(tempBitmap.getHeight() * scale);

            fullscreenBitmap = Bitmap.createScaledBitmap(tempBitmap, scaledWidth, scaledHeight, true);
            if (tempBitmap != originalBitmap) tempBitmap.recycle();

            Dialog dialog = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
            dialog.setContentView(R.layout.dialog_fullscreen_image);
            dialog.setCancelable(true);
            if (dialog.getWindow() != null) {
                dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
                dialog.getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
            }

            ImageView fullImageView = dialog.findViewById(R.id.fullImageView);
            if (fullImageView != null) {
                fullImageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
                fullImageView.setImageBitmap(fullscreenBitmap);
                fullImageView.setOnClickListener(v -> {
                    if (fullscreenBitmap != null && !fullscreenBitmap.isRecycled()) fullscreenBitmap.recycle();
                    dialog.dismiss();
                });
            }

            Button btnClose = dialog.findViewById(R.id.btnClose);
            if (btnClose != null) {
                btnClose.setOnClickListener(v -> {
                    if (fullscreenBitmap != null && !fullscreenBitmap.isRecycled()) fullscreenBitmap.recycle();
                    dialog.dismiss();
                });
            }

            dialog.show();
        } catch (Exception e) {
            Toast.makeText(this, "Fullscreen error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void showConfirmLayout() {
        confirmLayout.setVisibility(View.VISIBLE);
        btnCapture.setVisibility(View.GONE);
        btnGallery.setVisibility(View.GONE);
        tvResult.setText("Perfect " + cropNames[selectedCropIndex] + " image! Tap to zoom → Diagnose for AI analysis");
    }

    private void resetScreen() {
        confirmLayout.setVisibility(View.GONE);
        if (capturedBitmap != null && !capturedBitmap.isRecycled()) {
            capturedBitmap.recycle();
            capturedBitmap = null;
        }
        if (originalBitmap != null && !originalBitmap.isRecycled()) {
            originalBitmap.recycle();
            originalBitmap = null;
        }
        if (fullscreenBitmap != null && !fullscreenBitmap.isRecycled()) {
            fullscreenBitmap.recycle();
            fullscreenBitmap = null;
        }
        galleryImageUri = null;
        currentPhotoPath = null;
        background.setVisibility(View.VISIBLE);
        imageView.setImageBitmap(null);
        imageContainer.setVisibility(View.GONE);
        imageView.setOnClickListener(null);
        btnCapture.setVisibility(View.VISIBLE);
        btnGallery.setVisibility(View.VISIBLE);

        setBottomNavActive(btnHome);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (diseaseDetector != null) {
            diseaseDetector.close();
        }
        // Recycle bitmaps
        if (capturedBitmap != null && !capturedBitmap.isRecycled()) capturedBitmap.recycle();
        if (originalBitmap != null && !originalBitmap.isRecycled()) originalBitmap.recycle();
        if (fullscreenBitmap != null && !fullscreenBitmap.isRecycled()) fullscreenBitmap.recycle();
        // Dismiss dialogs
        if (guideDialog != null && guideDialog.isShowing()) guideDialog.dismiss();
        if (infoDialog != null && infoDialog.isShowing()) infoDialog.dismiss();
        if (supportDialog != null && supportDialog.isShowing()) supportDialog.dismiss();
    }
}
