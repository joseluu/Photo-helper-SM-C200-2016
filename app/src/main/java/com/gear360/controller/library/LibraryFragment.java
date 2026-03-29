package com.gear360.controller.library;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.gear360.controller.R;

public class LibraryFragment extends Fragment {

    private LibraryViewModel viewModel;
    private LibraryAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_library, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(LibraryViewModel.class);

        RecyclerView grid = view.findViewById(R.id.photo_grid);
        TextView emptyText = view.findViewById(R.id.empty_text);

        adapter = new LibraryAdapter();
        grid.setLayoutManager(new GridLayoutManager(requireContext(), 3));
        grid.setAdapter(adapter);

        viewModel.getPhotos().observe(getViewLifecycleOwner(), photos -> {
            adapter.setPhotos(photos);
            emptyText.setVisibility(photos.isEmpty() ? View.VISIBLE : View.GONE);
            grid.setVisibility(photos.isEmpty() ? View.GONE : View.VISIBLE);
        });
    }
}
