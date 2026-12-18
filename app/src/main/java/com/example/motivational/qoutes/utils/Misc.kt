package com.example.motivational.qoutes.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import android.widget.FrameLayout
import com.example.motivational.qoutes.R
import com.google.android.material.snackbar.Snackbar

object Misc {
    const val logKey: String = "logKey"
    var clipboard: ClipboardManager?=null
    var clip: ClipData?=null
    private var rndmNmbr=0
    var wallpaperInt=0

    fun zoomInView(view: View, context: Context, duration: Int) {
        view.visibility = View.VISIBLE
        val a: Animation =
            AnimationUtils.loadAnimation(context, R.anim.zoom_in)
        a.duration = duration.toLong()
        view.startAnimation(a)
    }


    fun showProgressD(context: Context):CustomDialog{
        val customDialog = CustomDialog(context)
        customDialog.show()
        return customDialog
    }

    fun showGuide(context: Context, animationName:String, data: String):GuidesDialog{
        val customDialog = GuidesDialog(context, animationName, data)
        customDialog.show()
        return customDialog
    }

    fun copyToClip(context:Context, text:String){
        clipboard=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clip =ClipData.newPlainText("Qoutes", text)
        clipboard?.setPrimaryClip(clip!!)
    }
    fun showSnackBar(viw: View,text:String){
        val snack = Snackbar.make(
            viw,
            text,
            Snackbar.LENGTH_LONG
        )
        val view: View = snack.view
        val params = view.layoutParams as FrameLayout.LayoutParams
        params.gravity = Gravity.CENTER
        view.layoutParams = params
        snack.duration=2000
        snack.show()
    }

    fun getRandom():Int{
        if (rndmNmbr>=33){
            rndmNmbr=0
        }
        else{
            rndmNmbr+=1
        }
        return rndmNmbr
    }
    fun getNextWallpaper(indx:Int):Int{
        if (indx>=32){
            return 0
        }
        else{
            return indx+1
        }
    }
}
