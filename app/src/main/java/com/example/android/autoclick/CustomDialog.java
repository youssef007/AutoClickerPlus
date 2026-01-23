package com.example.android.autoclick;

import android.app.Dialog;
import android.content.Context;
import android.os.Build;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.TextView;

public class CustomDialog {

    public interface OnClickListener {
        void onClick();
    }

    public interface OnItemClickListener {
        void onItemClick(int position, String item);
    }

    // Builder pattern for custom dialog
    public static class Builder {
        private Context context;
        private String title;
        private String message;
        private String positiveText;
        private String negativeText;
        private String neutralText;
        private OnClickListener positiveListener;
        private OnClickListener negativeListener;
        private OnClickListener neutralListener;
        private View customView;
        private String[] items;
        private OnItemClickListener itemClickListener;

        public Builder(Context context) {
            this.context = context;
        }

        public Builder setTitle(String title) {
            this.title = title;
            return this;
        }

        public Builder setMessage(String message) {
            this.message = message;
            return this;
        }

        public Builder setPositiveButton(String text, OnClickListener listener) {
            this.positiveText = text;
            this.positiveListener = listener;
            return this;
        }

        public Builder setNegativeButton(String text, OnClickListener listener) {
            this.negativeText = text;
            this.negativeListener = listener;
            return this;
        }

        public Builder setNeutralButton(String text, OnClickListener listener) {
            this.neutralText = text;
            this.neutralListener = listener;
            return this;
        }

        public Builder setView(View view) {
            this.customView = view;
            return this;
        }

        public Builder setItems(String[] items, OnItemClickListener listener) {
            this.items = items;
            this.itemClickListener = listener;
            return this;
        }

        public Dialog create() {
            Dialog dialog = new Dialog(context, R.style.CustomDialogTheme);

            dialog.setCancelable(true);

            // Set window type for overlay
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                dialog.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
            } else {
                dialog.getWindow().setType(WindowManager.LayoutParams.TYPE_SYSTEM_ALERT);
            }

            // Check if it's a list dialog
            if (items != null && items.length > 0) {
                createListDialog(dialog);
            } else {
                createStandardDialog(dialog);
            }

            return dialog;
        }

        private void createListDialog(Dialog dialog) {
            View view = LayoutInflater.from(context).inflate(R.layout.custom_dialog_list, null);

            TextView titleView = view.findViewById(R.id.dialogTitle);
            ListView listView = view.findViewById(R.id.dialogListView);
            Button cancelButton = view.findViewById(R.id.dialogButtonCancel);

            if (title != null) {
                titleView.setText(title);
            }

            // Create custom adapter
            ArrayAdapter<String> adapter = new ArrayAdapter<String>(
                    context,
                    R.layout.dialog_list_item,
                    android.R.id.text1,
                    items
            );
            listView.setAdapter(adapter);

            listView.setOnItemClickListener((parent, itemView, position, id) -> {
                if (itemClickListener != null) {
                    itemClickListener.onItemClick(position, items[position]);
                }
                dialog.dismiss();
            });

            cancelButton.setOnClickListener(v -> dialog.dismiss());

            dialog.setContentView(view);
        }

        private void createStandardDialog(Dialog dialog) {
            View view = LayoutInflater.from(context).inflate(R.layout.custom_dialog, null);

            TextView titleView = view.findViewById(R.id.dialogTitle);
            TextView messageView = view.findViewById(R.id.dialogMessage);
            FrameLayout contentView = view.findViewById(R.id.dialogContent);
            Button positiveButton = view.findViewById(R.id.dialogButtonPositive);
            Button negativeButton = view.findViewById(R.id.dialogButtonNegative);
            Button neutralButton = view.findViewById(R.id.dialogButtonNeutral);

            if (title != null) {
                titleView.setText(title);
            }

            if (message != null) {
                messageView.setText(message);
                messageView.setVisibility(View.VISIBLE);
            }

            if (customView != null) {
                contentView.addView(customView);
            }

            if (positiveText != null) {
                positiveButton.setText(positiveText);
                positiveButton.setVisibility(View.VISIBLE);
                positiveButton.setOnClickListener(v -> {
                    if (positiveListener != null) {
                        positiveListener.onClick();
                    }
                    dialog.dismiss();
                });
            }

            if (negativeText != null) {
                negativeButton.setText(negativeText);
                negativeButton.setVisibility(View.VISIBLE);
                negativeButton.setOnClickListener(v -> {
                    if (negativeListener != null) {
                        negativeListener.onClick();
                    }
                    dialog.dismiss();
                });
            }

            if (neutralText != null) {
                neutralButton.setText(neutralText);
                neutralButton.setVisibility(View.VISIBLE);
                neutralButton.setOnClickListener(v -> {
                    if (neutralListener != null) {
                        neutralListener.onClick();
                    }
                    dialog.dismiss();
                });
            }

            dialog.setContentView(view);
        }

        public void show() {
            create().show();
        }
    }
}
