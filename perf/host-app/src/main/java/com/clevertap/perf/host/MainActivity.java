package com.clevertap.perf.host;

import android.content.Context;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.google.android.material.button.MaterialButton;

/**
 * A typical first screen: an AppCompat activity with a Material button, a RecyclerView list and a
 * WorkManager job. It records a screen-view event, as most apps do on their home screen, then
 * calls reportFullyDrawn() once the list has drawn, so the start-up benchmark also gets
 * "time to full display".
 */
public class MainActivity extends AppCompatActivity {

    public static class SyncWorker extends Worker {

        public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
            super(context, params);
        }

        @NonNull
        @Override
        public Result doWork() {
            return Result.success();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        MaterialButton button = new MaterialButton(this);
        button.setText("Sync");
        root.addView(button);

        RecyclerView list = new RecyclerView(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(new RowAdapter());
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        WorkManager.getInstance(this).enqueue(OneTimeWorkRequest.from(SyncWorker.class));
        Sdk.pushEvent("Home Viewed");

        // Macrobenchmark measures "time to full display" up to the first frame drawn AFTER
        // reportFullyDrawn(). If nothing changes on screen, no such frame exists and the run fails
        // with "No RT frame slice ... ends after reportFullyDrawn". So report, then ask for one
        // more frame.
        list.post(() -> {
            reportFullyDrawn();
            root.invalidate();
        });
    }

    private static final class RowAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            TextView row = new TextView(parent.getContext());
            row.setPadding(32, 32, 32, 32);
            return new RecyclerView.ViewHolder(row) {
            };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            ((TextView) holder.itemView).setText("Row " + position);
        }

        @Override
        public int getItemCount() {
            return 50;
        }
    }
}
