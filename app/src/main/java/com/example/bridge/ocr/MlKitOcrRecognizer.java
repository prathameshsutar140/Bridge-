package com.example.bridge.ocr;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions;
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runs on-device ML Kit Text Recognition (OCR) using the appropriate script client
 * alongside ImageQualityAnalyzer checks.
 */
public class MlKitOcrRecognizer {

    public interface OcrCallback {
        void onSuccess(
                String extractedText,
                String scriptLabel,
                ImageQualityAnalyzer.QualityReport qualityReport);

        void onError(String errorMessage, ImageQualityAnalyzer.QualityReport qualityReport);
    }

    private final Context appContext;
    private final ExecutorService executorService;
    private final Handler mainHandler;
    private final Map<OcrScriptMapper.OcrScript, TextRecognizer> recognizers =
            new EnumMap<>(OcrScriptMapper.OcrScript.class);

    public MlKitOcrRecognizer(Context context) {
        this.appContext = context.getApplicationContext();
        this.executorService = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public void recognizeFromUri(Uri imageUri, String sourceLanguageCode, OcrCallback callback) {
        if (imageUri == null) {
            callback.onError("No image selected for OCR.", null);
            return;
        }

        OcrScriptMapper.OcrScript script = OcrScriptMapper.resolveScript(sourceLanguageCode);

        executorService.execute(() -> {
            ImageQualityAnalyzer.QualityReport qualityReport = inspectUriQuality(imageUri);

            try {
                InputImage inputImage = InputImage.fromFilePath(appContext, imageUri);
                TextRecognizer recognizer = getOrCreateRecognizer(script);
                recognizer.process(inputImage)
                        .addOnSuccessListener(visionText -> {
                            String text = visionText != null && visionText.getText() != null
                                    ? visionText.getText().trim()
                                    : "";
                            mainHandler.post(() ->
                                    callback.onSuccess(text, script.getDisplayLabel(), qualityReport));
                        })
                        .addOnFailureListener(e -> {
                            String msg = (e != null && e.getMessage() != null)
                                    ? e.getMessage()
                                    : "OCR recognition failed.";
                            mainHandler.post(() -> callback.onError(msg, qualityReport));
                        });
            } catch (IOException e) {
                mainHandler.post(() ->
                        callback.onError("Unable to read selected image: " + e.getMessage(), qualityReport));
            }
        });
    }

    private ImageQualityAnalyzer.QualityReport inspectUriQuality(Uri uri) {
        BitmapFactory.Options boundsOpts = new BitmapFactory.Options();
        boundsOpts.inJustDecodeBounds = true;
        try (InputStream boundsStream = appContext.getContentResolver().openInputStream(uri)) {
            if (boundsStream == null) {
                return null;
            }
            BitmapFactory.decodeStream(boundsStream, null, boundsOpts);
        } catch (Exception ignored) {
            return null;
        }

        int rawW = boundsOpts.outWidth;
        int rawH = boundsOpts.outHeight;
        if (rawW <= 0 || rawH <= 0) {
            return ImageQualityAnalyzer.evaluateMetrics(0, 0, 0.0, 0.0);
        }
        if (rawW < 320 || rawH < 240) {
            return ImageQualityAnalyzer.evaluateMetrics(rawW, rawH, 128.0, 20.0);
        }

        int sampleSize = 1;
        while ((rawW / sampleSize) > 640 || (rawH / sampleSize) > 640) {
            sampleSize *= 2;
        }

        BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
        decodeOpts.inSampleSize = sampleSize;
        Bitmap sampled = null;
        try (InputStream imgStream = appContext.getContentResolver().openInputStream(uri)) {
            if (imgStream != null) {
                sampled = BitmapFactory.decodeStream(imgStream, null, decodeOpts);
            }
            if (sampled == null) {
                return null;
            }
            ImageQualityAnalyzer.QualityReport report = ImageQualityAnalyzer.analyzeBitmap(sampled);
            return new ImageQualityAnalyzer.QualityReport(
                    report.isPoorQuality(),
                    report.getWarningMessage(),
                    report.getAverageBrightness(),
                    report.getContrastScore()
            );
        } catch (Exception ignored) {
            return null;
        } finally {
            if (sampled != null) {
                sampled.recycle();
            }
        }
    }

    private synchronized TextRecognizer getOrCreateRecognizer(OcrScriptMapper.OcrScript script) {
        OcrScriptMapper.OcrScript effectiveScript =
                script == OcrScriptMapper.OcrScript.UNSUPPORTED_ON_DEVICE
                        ? OcrScriptMapper.OcrScript.LATIN
                        : script;
        TextRecognizer existing = recognizers.get(effectiveScript);
        if (existing != null) {
            return existing;
        }
        TextRecognizer created;
        switch (effectiveScript) {
            case DEVANAGARI:
                created = TextRecognition.getClient(
                        new DevanagariTextRecognizerOptions.Builder().build());
                break;
            case CHINESE:
                created = TextRecognition.getClient(
                        new ChineseTextRecognizerOptions.Builder().build());
                break;
            case JAPANESE:
                created = TextRecognition.getClient(
                        new JapaneseTextRecognizerOptions.Builder().build());
                break;
            case KOREAN:
                created = TextRecognition.getClient(
                        new KoreanTextRecognizerOptions.Builder().build());
                break;
            case LATIN:
            default:
                created = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
                break;
        }
        recognizers.put(effectiveScript, created);
        return created;
    }

    public synchronized void release() {
        for (TextRecognizer recognizer : recognizers.values()) {
            try {
                recognizer.close();
            } catch (Exception ignored) {
            }
        }
        recognizers.clear();
        executorService.shutdownNow();
    }
}
