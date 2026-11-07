package com.glintbox.app.util

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.consumePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * "Support Glintbox": optional one-time tips through Google Play. Nothing in the app is locked behind
 * them. The products are consumable, so people can tip more than once.
 *
 * Create these one-time products in Play Console → Monetize → Products → In-app products:
 * support_small, support_medium, support_large.
 */
class SupportStore(context: Context) {

    sealed interface State {
        data object Loading : State
        /** Not installed from Play, or the products aren't set up yet. */
        data object Unavailable : State
        data class Ready(val products: List<ProductDetails>) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow<State>(State.Loading)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _thanks = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Fires once a tip has gone through. */
    val thanks: SharedFlow<Unit> = _thanks.asSharedFlow()

    private val listener = PurchasesUpdatedListener { result, purchases ->
        if (result.responseCode == BillingClient.BillingResponseCode.OK) purchases?.forEach(::finish)
    }

    private val client = BillingClient.newBuilder(context.applicationContext)
        .setListener(listener)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    fun connect() {
        if (client.isReady) {
            load()
            return
        }
        _state.value = State.Loading
        scope.launch {
            delay(8_000)
            if (_state.value == State.Loading) _state.value = State.Unavailable
        }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) load() else _state.value = State.Unavailable
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    private fun load() = scope.launch {
        // Don't spin forever if Play never answers (no products set up, sideloaded build, no account).
        val timeout = launch {
            delay(8_000)
            if (_state.value == State.Loading) _state.value = State.Unavailable
        }
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                PRODUCT_IDS.map {
                    QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.INAPP).build()
                },
            )
            .build()
        val result = client.queryProductDetails(params)
        val products = result.productDetailsList.orEmpty().sortedBy { it.oneTimePurchaseOfferDetails?.priceAmountMicros ?: 0 }
        _state.value = if (products.isEmpty()) State.Unavailable else State.Ready(products)
        timeout.cancel()

        // A tip that was paid but not finished last time (app closed mid-way).
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build())
            .purchasesList.forEach(::finish)
    }

    fun buy(activity: Activity, product: ProductDetails) {
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(product).build()))
            .build()
        client.launchBillingFlow(activity, params)
    }

    private fun finish(purchase: Purchase) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return
        scope.launch {
            val result = client.consumePurchase(ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build())
            if (result.billingResult.responseCode == BillingClient.BillingResponseCode.OK) _thanks.tryEmit(Unit)
        }
    }

    companion object {
        val PRODUCT_IDS = listOf("support_small", "support_medium", "support_large")
    }
}
