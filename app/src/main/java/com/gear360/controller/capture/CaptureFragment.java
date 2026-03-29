package com.gear360.controller.capture;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.gear360.controller.R;
import com.google.android.material.button.MaterialButton;

public class CaptureFragment extends Fragment {

    private CaptureViewModel viewModel;
    private View statusDot;
    private TextView statusText;
    private TextView cameraInfo;
    private ProgressBar progressBar;
    private TextView progressText;
    private MaterialButton btnConnect;
    private MaterialButton btnTakePhoto;

    private final ActivityResultLauncher<String> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    viewModel.takePhoto(requireContext());
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_capture, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(CaptureViewModel.class);

        statusDot = view.findViewById(R.id.status_dot);
        statusText = view.findViewById(R.id.status_text);
        cameraInfo = view.findViewById(R.id.camera_info);
        progressBar = view.findViewById(R.id.progress_bar);
        progressText = view.findViewById(R.id.progress_text);
        btnConnect = view.findViewById(R.id.btn_connect);
        btnTakePhoto = view.findViewById(R.id.btn_take_photo);

        btnConnect.setOnClickListener(v -> viewModel.toggleConnection(requireContext()));
        btnTakePhoto.setOnClickListener(v -> takePhotoWithPermission());

        viewModel.getConnectionState().observe(getViewLifecycleOwner(), state -> {
            switch (state) {
                case DISCONNECTED:
                    statusDot.setBackgroundResource(R.drawable.status_dot_red);
                    statusText.setText(R.string.status_disconnected);
                    btnConnect.setText(R.string.btn_connect);
                    btnTakePhoto.setEnabled(false);
                    cameraInfo.setVisibility(View.GONE);
                    break;
                case CONNECTING:
                    statusDot.setBackgroundResource(R.drawable.status_dot_orange);
                    statusText.setText(R.string.status_connecting);
                    btnConnect.setEnabled(false);
                    btnTakePhoto.setEnabled(false);
                    break;
                case CONNECTED:
                    statusDot.setBackgroundResource(R.drawable.status_dot_green);
                    statusText.setText(R.string.status_connected);
                    btnConnect.setText(R.string.btn_disconnect);
                    btnConnect.setEnabled(true);
                    btnTakePhoto.setEnabled(true);
                    break;
            }
        });

        viewModel.getCameraInfoText().observe(getViewLifecycleOwner(), info -> {
            if (info != null && !info.isEmpty()) {
                cameraInfo.setText(info);
                cameraInfo.setVisibility(View.VISIBLE);
            } else {
                cameraInfo.setVisibility(View.GONE);
            }
        });

        viewModel.isBusy().observe(getViewLifecycleOwner(), busy -> {
            progressBar.setVisibility(busy ? View.VISIBLE : View.GONE);
            btnTakePhoto.setEnabled(!busy);
        });

        viewModel.getProgressMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg != null && !msg.isEmpty()) {
                progressText.setText(msg);
                progressText.setVisibility(View.VISIBLE);
            } else {
                progressText.setVisibility(View.GONE);
            }
        });
    }

    private void takePhotoWithPermission() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            viewModel.takePhoto(requireContext());
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
        }
    }
}
