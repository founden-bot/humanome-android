package co.humanome.app.pro

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import co.humanome.app.data.Site
import co.humanome.app.data.tr
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import java.io.IOException
import java.text.NumberFormat
import java.util.Currency
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Humanome Pro: bought here through Google Play, or held by an account that has it on humanome.co. */
class Pro(context: Context, private val site: Site, private val scope: CoroutineScope) {
    enum class Plan(val id: String) { Yearly("yearly"), Monthly("monthly") }

    /** A plan as Google Play sells it to this person. */
    class Offer(val plan: Plan, val price: String, val micros: Long, val currency: String, val token: String, val product: ProductDetails) {
        /** A year's price by the month, written the way the store writes its prices. */
        val perMonth: String
            get() = NumberFormat.getCurrencyInstance().also { it.currency = Currency.getInstance(currency) }.format(micros / 12 / 1_000_000.0)
    }

    var offers by mutableStateOf<Map<Plan, Offer>>(emptyMap())
        private set
    var loadFailed by mutableStateOf(false)
        private set

    /** Pro bought with this Google account. */
    var store by mutableStateOf<Purchase?>(null)
        private set
    var storePlan by mutableStateOf<Plan?>(null)
        private set

    /** Pro of the signed-in Humanome account. */
    var web by mutableStateOf(false)
    var demo by mutableStateOf(false)
    var buying by mutableStateOf(false)
        private set
    var note by mutableStateOf<String?>(null)

    val isOn: Boolean get() = store != null || web || demo

    /** The service now counts this purchase: the tutor's allowance has changed. */
    var onClaimed: suspend () -> Unit = {}

    /** The last purchase the service was told about, so it is told once each launch and at each change. */
    private var claimed: String? = null

    // Google Play answers on threads of its own, so everything it says is taken to the main one first.
    private val client = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, bought -> scope.launch { answered(result, bought.orEmpty()) } }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    fun start() {
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                scope.launch {
                    if (result.responseCode == BillingResponseCode.OK) {
                        load()
                        refresh()
                    } else {
                        loadFailed = offers.isEmpty()
                    }
                }
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    fun close() = client.endConnection()

    fun load() {
        loadFailed = false
        val product = QueryProductDetailsParams.Product.newBuilder().setProductId(PRODUCT).setProductType(ProductType.SUBS).build()
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()) { _, found ->
            scope.launch {
                val details = found.productDetailsList.firstOrNull()
                offers = details?.subscriptionOfferDetails.orEmpty().mapNotNull { o ->
                    val plan = Plan.entries.firstOrNull { it.id == o.basePlanId } ?: return@mapNotNull null
                    val phase = o.pricingPhases.pricingPhaseList.lastOrNull() ?: return@mapNotNull null
                    if (o.offerId != null || details == null) return@mapNotNull null
                    Offer(plan, phase.formattedPrice, phase.priceAmountMicros, phase.priceCurrencyCode, o.offerToken, details)
                }.associateBy { it.plan }
                loadFailed = offers.isEmpty()
            }
        }
    }

    /** What this Google account holds now. */
    fun refresh() {
        if (!client.isReady) return
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(ProductType.SUBS).build()) { result, held ->
            scope.launch { if (result.responseCode == BillingResponseCode.OK) take(held) }
        }
    }

    private fun take(held: List<Purchase>) {
        val now = held.firstOrNull { PRODUCT in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }
        store = now
        if (now == null) {
            storePlan = null
            return
        }
        // Google gives the money back for a purchase nobody acknowledged within three days.
        if (!now.isAcknowledged) {
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(now.purchaseToken).build()) { }
        }
        // Pro is open here already: telling the service must not wait on a slow connection.
        scope.launch { claim(now.purchaseToken) }
    }

    /** Hands the purchase's token to the service, which asks Google about it, so the tutor answers under Pro. */
    private suspend fun claim(token: String) {
        if (claimed == token) return
        try {
            val answer = site.send("POST", "/api/play-store/claim", JSONObject().put("token", token)).json
            if (!answer.optBoolean("active")) return
            storePlan = Plan.entries.firstOrNull { it.id == answer.optString("plan") }
            claimed = token
            onClaimed()
        } catch (_: IOException) {
            // Told at the next launch.
        }
    }

    fun buy(offer: Offer, screen: Activity) {
        note = null
        val item = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(offer.product).setOfferToken(offer.token).build()
        val opened = client.launchBillingFlow(screen, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(item)).build())
        buying = opened.responseCode == BillingResponseCode.OK
        if (!buying) note = failed()
    }

    private fun failed() = tr("The purchase didn't go through, and you were not charged. Please try again.")

    private fun answered(result: BillingResult, bought: List<Purchase>) {
        buying = false
        when (result.responseCode) {
            BillingResponseCode.OK ->
                if (bought.any { it.purchaseState == Purchase.PurchaseState.PENDING }) note = tr("Waiting for the payment. Pro opens as soon as it goes through.") else take(bought)
            BillingResponseCode.USER_CANCELED -> Unit
            BillingResponseCode.ITEM_ALREADY_OWNED -> refresh()
            else -> note = failed()
        }
    }

    /** One line on the plan held. */
    val status: String
        get() {
            val held = store ?: return if (web) tr("Through your Humanome account.") else ""
            val plan = when (storePlan) {
                Plan.Yearly -> tr("Yearly")
                Plan.Monthly -> tr("Monthly")
                null -> tr("Pro")
            }
            return if (held.isAutoRenewing) tr("{0}. Renews through Google Play.", plan) else tr("{0}. Canceled. It stays open until the paid time ends.", plan)
        }

    companion object {
        const val PRODUCT = "pro"
        fun manage(context: Context) = context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions?sku=$PRODUCT&package=${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
