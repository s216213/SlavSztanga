package pl.cksslavia.slavsztanga.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Otwarcie karty aplikacji w Google Play.
 * Najpierw aplikacja Sklepu (`market://`), a gdy jej nie ma — przeglądarka.
 */
object PlayStore {
    fun marketUri(packageName: String): String = "market://details?id=$packageName"

    fun webUri(packageName: String): String =
        "https://play.google.com/store/apps/details?id=$packageName"

    fun listingIntents(packageName: String): Pair<Intent, Intent> {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse(marketUri(packageName)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val web = Intent(Intent.ACTION_VIEW, Uri.parse(webUri(packageName)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return market to web
    }

    fun openListing(context: Context) {
        val (market, web) = listingIntents(context.packageName)
        try {
            context.startActivity(market)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(web)
        }
    }
}
