package com.example.manager

import android.content.Context
import android.view.WindowManager
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.app.AlertDialog

object DialogColorizer {
    fun apply(
        dialog: AlertDialog,
        context: Context,
        @ColorRes positiveColor: Int = R.color.primary_gold,
        @ColorRes negativeColor: Int = R.color.text_secondary,
        @ColorRes neutralColor: Int = R.color.text_secondary
    ) {
        dialog.window?.setBackgroundDrawable(
            AppCompatResources.getDrawable(context, R.drawable.bg_driver_dialog)
        )
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        dialog.findViewById<TextView>(com.google.android.material.R.id.alertTitle)
            ?.setTextColor(context.getColor(R.color.dialog_title))
        dialog.findViewById<TextView>(android.R.id.message)
            ?.setTextColor(context.getColor(R.color.dialog_body))

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            ?.setTextColor(context.getColor(positiveColor))
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
            ?.setTextColor(context.getColor(negativeColor))
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
            ?.setTextColor(context.getColor(neutralColor))
    }
}
