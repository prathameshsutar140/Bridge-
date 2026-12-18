package com.example.bridge.ui.camera;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.CameraInfoUnavailableException;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;

import com.example.R;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.preferences.BridgePreferences;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.ocr.OcrScriptMapper;
import com.example.bridge.speech.TtsHelper;
import com.example.bridge.translator.TranslationResult;
import com.example.bridge.ui.ai.AiAssistBottomSheet;
import com.example.bridge.ui.common.BridgeViewModel;
import com.example.bridge.ui.languages.LanguagePickerBottomSheet;
import com.example.databinding.FragmentCameraTranslatorBinding;
import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.util.concurrent.ExecutionException;

/**
 * Camera & Photo Translator screen integrating CameraX live capture, zero-permission
 * Android Photo Picker, ML Kit Text Recognition (OCR), image quality warnings,
 * editable extracted text, and translation playback/sharing.
 */
public class CameraTranslatorFragment extends Fragment {

    private FragmentCameraTranslatorBinding binding;
    private BridgeViewModel sharedViewModel;
    private CameraTranslatorViewModel cameraViewModel;
    private TtsHelper ttsHelper;

    private ProcessCameraProvider cameraProvider;
    private ImageCapture imageCapture;
    private boolean isCameraBound = false;

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (Boolean.TRUE.equals(isGranted)) {
                    startLiveCamera();
                } else if (binding != null) {
                    binding.tvCameraPlaceholderMsg.setText(R.string.camera_permission_denied);
                }
            });

    private final ActivityResultLauncher<PickVisualMediaRequest> photoPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null && isAdded()) {
                    unbindCamera();
                    cameraViewModel.processImageUri(
                            uri,
                            sharedViewModel.getSourceLanguage().getCode(),
                            sharedViewModel.getTargetLanguage().getCode());
                }
            });

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentCameraTranslatorBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        sharedViewModel = new ViewModelProvider(requireActivity()).get(BridgeViewModel.class);
        cameraViewModel = new ViewModelProvider(this).get(CameraTranslatorViewModel.class);
        ttsHelper = new TtsHelper(requireContext());

        setupLanguagePickerListener();
        observeViewModels();
        setupListeners();

        if (cameraViewModel.getSelectedImageUri().getValue() == null
                && ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startLiveCamera();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) {
            boolean aiEnabled = new BridgePreferences(requireContext()).isAiAssistEnabled();
            binding.btnCameraAiAssist.setVisibility(aiEnabled ? View.VISIBLE : View.GONE);
        }
    }

    private void setupLanguagePickerListener() {
        getChildFragmentManager().setFragmentResultListener(
                LanguagePickerBottomSheet.REQUEST_KEY,
                getViewLifecycleOwner(),
                (requestKey, result) -> {
                    String code = result.getString(LanguagePickerBottomSheet.RESULT_CODE);
                    boolean isSource = result.getBoolean(LanguagePickerBottomSheet.RESULT_IS_SOURCE);
                    if (code != null) {
                        if (isSource) {
                            sharedViewModel.setSourceLanguage(code);
                        } else {
                            sharedViewModel.setTargetLanguage(code);
                        }
                    }
                }
        );
    }

    private void observeViewModels() {
        sharedViewModel.getSourceLanguageCode().observe(getViewLifecycleOwner(), code -> {
            LanguageItem item = LanguageRegistry.getByCode(code);
            binding.tvCameraSourceName.setText(item.getEnglishName());
            cameraViewModel.updateScriptBadge(code);
            updateScriptNotice(code);
        });

        sharedViewModel.getTargetLanguageCode().observe(getViewLifecycleOwner(), code -> {
            LanguageItem item = LanguageRegistry.getByCode(code);
            binding.tvCameraTargetName.setText(item.getEnglishName());
        });

        cameraViewModel.getSelectedImageUri().observe(getViewLifecycleOwner(), uri -> {
            if (uri != null) {
                binding.ivCapturedPreview.setVisibility(View.VISIBLE);
                binding.ivCapturedPreview.setImageURI(null);
                binding.ivCapturedPreview.setImageURI(uri);
                binding.previewCameraView.setVisibility(View.GONE);
                binding.layoutCameraPlaceholder.setVisibility(View.GONE);
                binding.btnToggleLiveCamera.setVisibility(View.VISIBLE);
                binding.btnCameraRescan.setVisibility(View.VISIBLE);
            } else {
                binding.ivCapturedPreview.setVisibility(View.GONE);
                binding.btnToggleLiveCamera.setVisibility(View.GONE);
                binding.btnCameraRescan.setVisibility(View.GONE);
                if (!isCameraBound) {
                    binding.layoutCameraPlaceholder.setVisibility(View.VISIBLE);
                    binding.previewCameraView.setVisibility(View.GONE);
                }
            }
        });

        cameraViewModel.getOcrScriptLabel().observe(getViewLifecycleOwner(), label -> {
            if (label != null) {
                binding.tvCameraScriptBadge.setText(label);
            }
        });

        cameraViewModel.getQualityWarning().observe(getViewLifecycleOwner(), warning -> {
            if (warning == null || warning.isEmpty()) {
                binding.cardCameraQualityWarning.setVisibility(View.GONE);
            } else {
                binding.cardCameraQualityWarning.setVisibility(View.VISIBLE);
                binding.tvCameraQualityWarning.setText(warning);
            }
        });

        cameraViewModel.getLoading().observe(getViewLifecycleOwner(), isLoading -> {
            boolean busy = Boolean.TRUE.equals(isLoading);
            binding.layoutCameraLoading.setVisibility(busy ? View.VISIBLE : View.GONE);
            binding.btnCameraTranslate.setEnabled(!busy);
            binding.btnCapturePhoto.setEnabled(!busy);
            binding.btnPickPhoto.setEnabled(!busy);
        });

        cameraViewModel.getStatusMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg != null) {
                binding.tvCameraLoadingStatus.setText(msg);
            }
        });

        cameraViewModel.getExtractedText().observe(getViewLifecycleOwner(), text -> {
            String current = binding.etCameraExtractedText.getText() != null
                    ? binding.etCameraExtractedText.getText().toString()
                    : "";
            if (text != null && !text.equals(current)) {
                binding.etCameraExtractedText.setText(text);
                binding.etCameraExtractedText.setSelection(text.length());
            }
        });

        cameraViewModel.getErrorMessage().observe(getViewLifecycleOwner(), err -> {
            if (err == null || err.isEmpty()) {
                binding.cardCameraError.setVisibility(View.GONE);
            } else {
                binding.cardCameraError.setVisibility(View.VISIBLE);
                binding.tvCameraError.setText(err);
            }
        });

        cameraViewModel.getResult().observe(getViewLifecycleOwner(), res -> {
            if (res == null) {
                binding.cardCameraResult.setVisibility(View.GONE);
                return;
            }
            binding.cardCameraResult.setVisibility(View.VISIBLE);
            binding.tvCameraTranslatedResult.setText(res.getTranslatedText());
            binding.tvCameraEngineUsed.setText(getString(R.string.text_engine_format, res.getEngineUsed()));
        });

        cameraViewModel.getCurrentFavorite().observe(getViewLifecycleOwner(), fav -> {
            boolean isFav = Boolean.TRUE.equals(fav);
            binding.btnCameraFavorite.setIconResource(
                    isFav ? R.drawable.ic_favorite : R.drawable.ic_star_outline);
        });
    }

    private void setupListeners() {
        binding.btnCameraBack.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigateUp());

        binding.btnCameraHistory.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigate(R.id.historyFragment));

        binding.btnCameraSource.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(true, sharedViewModel.getSourceLanguage().getCode())
                        .show(getChildFragmentManager(), "camera_source_picker"));

        binding.btnCameraTarget.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(false, sharedViewModel.getTargetLanguage().getCode())
                        .show(getChildFragmentManager(), "camera_target_picker"));

        binding.btnCameraSwap.setOnClickListener(v -> {
            if (!sharedViewModel.swapLanguages()) {
                Toast.makeText(requireContext(),
                        R.string.swap_auto_warning,
                        Toast.LENGTH_SHORT).show();
            }
        });

        binding.btnCameraEnableLive.setOnClickListener(v -> requestCameraOrStart());

        binding.btnCapturePhoto.setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                    != PackageManager.PERMISSION_GRANTED) {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
                return;
            }
            if (!isCameraBound || imageCapture == null) {
                startLiveCamera();
                Toast.makeText(requireContext(),
                        R.string.camera_starting_preview,
                        Toast.LENGTH_SHORT).show();
                return;
            }
            capturePhotoForOcr();
        });

        binding.btnPickPhoto.setOnClickListener(v ->
                photoPickerLauncher.launch(
                        new PickVisualMediaRequest.Builder()
                                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                                .build()
                ));

        binding.btnToggleLiveCamera.setOnClickListener(v -> {
            cameraViewModel.clearSelectedImage();
            requestCameraOrStart();
        });

        binding.btnCameraRescan.setOnClickListener(v -> {
            Uri uri = cameraViewModel.getSelectedImageUri().getValue();
            if (uri != null) {
                cameraViewModel.processImageUri(
                        uri,
                        sharedViewModel.getSourceLanguage().getCode(),
                        sharedViewModel.getTargetLanguage().getCode());
            }
        });

        binding.btnCameraTranslate.setOnClickListener(v -> {
            String text = binding.etCameraExtractedText.getText() != null
                    ? binding.etCameraExtractedText.getText().toString()
                    : "";
            cameraViewModel.translateExtractedText(
                    text,
                    sharedViewModel.getSourceLanguage().getCode(),
                    sharedViewModel.getTargetLanguage().getCode());
        });

        binding.btnCameraListen.setOnClickListener(v -> {
            TranslationResult res = cameraViewModel.getResult().getValue();
            if (res == null) {
                return;
            }
            ttsHelper.speak(res.getTranslatedText(), res.getTargetCode(), reason -> {
                if (isAdded()) {
                    Toast.makeText(requireContext(), reason, Toast.LENGTH_LONG).show();
                }
            });
        });

        binding.btnCameraCopy.setOnClickListener(v -> {
            TranslationResult res = cameraViewModel.getResult().getValue();
            if (res == null) {
                return;
            }
            ClipboardManager clipboard = (ClipboardManager)
                    requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(
                        ClipData.newPlainText("BRIDGE Camera Translation", res.getTranslatedText()));
                Toast.makeText(requireContext(), R.string.text_copied, Toast.LENGTH_SHORT).show();
            }
        });

        binding.btnCameraShare.setOnClickListener(v -> {
            TranslationResult res = cameraViewModel.getResult().getValue();
            if (res == null) {
                return;
            }
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/plain");
            shareIntent.putExtra(Intent.EXTRA_TEXT, res.getTranslatedText());
            startActivity(Intent.createChooser(shareIntent, getString(R.string.text_share)));
        });

        binding.btnCameraFavorite.setOnClickListener(v -> {
            cameraViewModel.toggleFavorite();
            boolean isFav = Boolean.TRUE.equals(cameraViewModel.getCurrentFavorite().getValue());
            Toast.makeText(requireContext(),
                    isFav ? R.string.text_favorited : R.string.text_unfavorited,
                    Toast.LENGTH_SHORT).show();
        });

        binding.btnCameraAiAssist.setOnClickListener(v -> {
            TranslationResult res = cameraViewModel.getResult().getValue();
            if (res == null) {
                return;
            }
            AiAssistBottomSheet.newTranslationInstance(
                    res.getSourceText(),
                    res.getTranslatedText(),
                    res.getResolvedSourceCode(),
                    res.getTargetCode()
            ).show(getChildFragmentManager(), "camera_ai_assist");
        });
    }

    private void updateScriptNotice(String sourceCode) {
        if (binding == null) {
            return;
        }
        if (LanguageRegistry.AUTO_CODE.equals(sourceCode)) {
            binding.cardCameraScriptNotice.setVisibility(View.VISIBLE);
            binding.tvCameraScriptNotice.setText(R.string.camera_script_auto_note);
        } else if (!OcrScriptMapper.isScriptSupportedOnDevice(sourceCode)) {
            LanguageItem item = LanguageRegistry.getByCode(sourceCode);
            binding.cardCameraScriptNotice.setVisibility(View.VISIBLE);
            binding.tvCameraScriptNotice.setText(
                    getString(R.string.camera_script_unsupported_note, item.getEnglishName()));
        } else {
            binding.cardCameraScriptNotice.setVisibility(View.GONE);
        }
    }

    private void requestCameraOrStart() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startLiveCamera();
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void startLiveCamera() {
        if (!requireContext().getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
            if (binding != null) {
                binding.tvCameraPlaceholderMsg.setText(R.string.camera_unavailable);
                binding.btnCameraEnableLive.setVisibility(View.GONE);
            }
            return;
        }

        ListenableFuture<ProcessCameraProvider> cameraProviderFuture =
                ProcessCameraProvider.getInstance(requireContext());
        cameraProviderFuture.addListener(() -> {
            if (!isAdded() || binding == null) {
                return;
            }
            try {
                cameraProvider = cameraProviderFuture.get();
                if (!cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                    binding.tvCameraPlaceholderMsg.setText(R.string.camera_unavailable);
                    return;
                }

                cameraProvider.unbindAll();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(binding.previewCameraView.getSurfaceProvider());

                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build();

                cameraProvider.bindToLifecycle(
                        getViewLifecycleOwner(),
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture
                );

                isCameraBound = true;
                binding.previewCameraView.setVisibility(View.VISIBLE);
                binding.ivCapturedPreview.setVisibility(View.GONE);
                binding.layoutCameraPlaceholder.setVisibility(View.GONE);
            } catch (ExecutionException | InterruptedException | CameraInfoUnavailableException
                    | IllegalArgumentException e) {
                isCameraBound = false;
                if (binding != null) {
                    binding.previewCameraView.setVisibility(View.GONE);
                    binding.layoutCameraPlaceholder.setVisibility(View.VISIBLE);
                    binding.tvCameraPlaceholderMsg.setText(R.string.camera_unavailable);
                }
            }
        }, ContextCompat.getMainExecutor(requireContext()));
    }

    private void capturePhotoForOcr() {
        if (imageCapture == null) {
            return;
        }
        File cachePhoto = new File(
                requireContext().getCacheDir(),
                "bridge_ocr_" + System.currentTimeMillis() + ".jpg");
        ImageCapture.OutputFileOptions outputOptions =
                new ImageCapture.OutputFileOptions.Builder(cachePhoto).build();

        imageCapture.takePicture(
                outputOptions,
                ContextCompat.getMainExecutor(requireContext()),
                new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull ImageCapture.OutputFileResults outputFileResults) {
                        if (!isAdded()) {
                            return;
                        }
                        Uri savedUri = outputFileResults.getSavedUri();
                        if (savedUri == null) {
                            savedUri = Uri.fromFile(cachePhoto);
                        }
                        unbindCamera();
                        cameraViewModel.processImageUri(
                                savedUri,
                                sharedViewModel.getSourceLanguage().getCode(),
                                sharedViewModel.getTargetLanguage().getCode());
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        if (isAdded()) {
                            Toast.makeText(requireContext(),
                                    getString(R.string.camera_capture_failed_format, exception.getMessage()),
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                }
        );
    }

    private void unbindCamera() {
        isCameraBound = false;
        if (cameraProvider != null) {
            try {
                cameraProvider.unbindAll();
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        unbindCamera();
        if (ttsHelper != null) {
            ttsHelper.shutdown();
            ttsHelper = null;
        }
        binding = null;
    }
}
