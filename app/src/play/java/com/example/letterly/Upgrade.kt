package com.example.letterly

import android.widget.Toast
import com.android.billingclient.api.*
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** One non-consumable. The local copy is only a cache of the last successful Play query. */
class Upgrade(private val activity: Letterly) : BillingClientStateListener {
    private val prefs = activity.getSharedPreferences("entitlement",0)
    private val product = "letterly_pro"
    val enabled = true
    val unlocked get() = prefs.getBoolean(product,false)
    private var connecting = false
    private var closed = false
    private val client = BillingClient.newBuilder(activity)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .setListener { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                purchases.orEmpty().forEach(::process)
                refresh()
            } else if (result.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
                refresh()
            } else if (result.responseCode != BillingClient.BillingResponseCode.USER_CANCELED) {
                message("Purchase unavailable. Please try again later.")
            }
        }.build()

    fun start() {
        if (closed || connecting) return
        if (client.isReady) refresh() else {
            connecting = true
            client.startConnection(this)
        }
    }

    override fun onBillingSetupFinished(result: BillingResult) {
        connecting = false
        if (result.responseCode == BillingClient.BillingResponseCode.OK) refresh()
    }
    override fun onBillingServiceDisconnected() { connecting = false }

    private fun refresh() {
        val request = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        client.queryPurchasesAsync(request) { result, purchases ->
            if (closed || result.responseCode != BillingClient.BillingResponseCode.OK) return@queryPurchasesAsync
            val owned = purchases.filter { product in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }
            if (owned.isEmpty()) prefs.edit().remove(product).apply()
            owned.forEach(::process)
        }
    }

    private fun process(purchase: Purchase) {
        if (closed || product !in purchase.products) return
        if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
            message("Payment pending. Features unlock after Play confirms payment.")
            return
        }
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return
        val first = !unlocked
        prefs.edit().putBoolean(product,true).apply()
        if (first) message("Lifetime features unlocked.")
        if (!purchase.isAcknowledged) {
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken).build()) { result ->
                if (result.responseCode != BillingClient.BillingResponseCode.OK)
                    message("Connect again to finish confirming your purchase.")
            }
        }
    }

    fun show() {
        if (unlocked) { message("Lifetime features are active."); return }
        if (!client.isReady) {
            start()
            message("Connect to Google Play to buy or restore.")
            return
        }
        val item = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(product).setProductType(BillingClient.ProductType.INAPP).build()
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder()
            .setProductList(listOf(item)).build()) { response, data ->
            activity.runOnUiThread {
                if (closed || activity.isFinishing) return@runOnUiThread
                val details = data.productDetailsList.firstOrNull()
                val offer = details?.oneTimePurchaseOfferDetails
                if (response.responseCode != BillingClient.BillingResponseCode.OK || offer == null) {
                    message("This purchase is unavailable. Checking existing purchases…")
                    refresh()
                    return@runOnUiThread
                }
                MaterialAlertDialogBuilder(activity).setTitle("Lifetime upgrade")
                    .setMessage("Save unlimited searches and export word lists. One payment, no subscription.")
                    .setNegativeButton("Cancel",null).setNeutralButton("Restore") { _,_ -> refresh() }
                    .setPositiveButton(offer.formattedPrice) { _,_ ->
                        val builder = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details)
                        offer.offerToken?.let { if (it.isNotBlank()) builder.setOfferToken(it) }
                        val result = client.launchBillingFlow(activity, BillingFlowParams.newBuilder()
                            .setProductDetailsParamsList(listOf(builder.build())).build())
                        if (result.responseCode != BillingClient.BillingResponseCode.OK)
                            message("Google Play could not open checkout.")
                    }.show()
            }
        }
    }

    private fun message(text: String) = activity.runOnUiThread {
        if (!closed) Toast.makeText(activity,text,Toast.LENGTH_LONG).show()
    }

    fun close() {
        closed = true
        client.endConnection()
    }
}
