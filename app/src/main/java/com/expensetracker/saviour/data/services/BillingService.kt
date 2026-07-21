package com.expensetracker.saviour.data.services

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.*
import com.expensetracker.saviour.data.stores.SubscriptionStore
import com.google.firebase.auth.ktx.auth
import com.google.firebase.functions.ktx.functions
import com.google.firebase.ktx.Firebase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.resume

/**
 * Wraps the Google Play Billing Library (v7+) for Saviour Plus subscriptions.
 *
 * Product IDs (create these in Play Console → Subscriptions):
 *   - saviour_plus_monthly  → ₹99/month
 *   - saviour_plus_annual   → ₹999/year
 *
 * Usage:
 *   1. Call [initialize] once from Application.onCreate or after user signs in.
 *   2. Call [launchPurchaseFlow] from a composable button click.
 *   3. The store's [SubscriptionStore.isPro] will update automatically.
 *
 * Server-side verification:
 *   After a purchase, validate the purchaseToken against the
 *   Google Play Developer API from your Firebase backend before granting Pro.
 *   This stub sets isPro locally — replace with a Cloud Function call for production.
 */
class BillingService(
    private val context: Context,
    private val subscriptionStore: SubscriptionStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var billingClient: BillingClient? = null

    // ── Product IDs ──────────────────────────────────────────────────────────

    enum class Plan(val productId: String) {
        MONTHLY("saviour_plus_monthly"),
        ANNUAL("saviour_plus_annual"),
    }

    // ── Lifecycle ────────────────────────────────────────────────────────────

    fun initialize() {
        if (billingClient?.isReady == true) return

        billingClient = BillingClient.newBuilder(context)
            .setListener { billingResult, purchases ->
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
                    scope.launch { handlePurchases(purchases) }
                }
            }
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
            )
            .build()

        billingClient?.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    Log.d(TAG, "Billing client connected")
                    scope.launch { restorePurchases() }
                } else {
                    Log.w(TAG, "Billing setup failed: ${result.debugMessage}")
                }
            }

            override fun onBillingServiceDisconnected() {
                Log.w(TAG, "Billing service disconnected — will retry on next purchase attempt")
                billingClient = null
            }
        })
    }

    fun destroy() {
        billingClient?.endConnection()
        billingClient = null
    }

    // ── Purchase flow ────────────────────────────────────────────────────────

    /**
     * Launches the Play Store purchase sheet for the given [plan].
     * Must be called from an Activity context.
     */
    suspend fun launchPurchaseFlow(activity: Activity, plan: Plan): BillingResult {
        val client = billingClient ?: run {
            initialize()
            return BillingResult.newBuilder()
                .setResponseCode(BillingClient.BillingResponseCode.SERVICE_DISCONNECTED)
                .setDebugMessage("Billing client not ready")
                .build()
        }

        // Query product details first
        val productDetails = queryProductDetails(client, plan) ?: return BillingResult.newBuilder()
            .setResponseCode(BillingClient.BillingResponseCode.ITEM_UNAVAILABLE)
            .setDebugMessage("Product details not found for ${plan.productId}")
            .build()

        // Pick the first offer (base plan)
        val offerToken = productDetails.subscriptionOfferDetails?.firstOrNull()?.offerToken
            ?: return BillingResult.newBuilder()
                .setResponseCode(BillingClient.BillingResponseCode.ITEM_UNAVAILABLE)
                .setDebugMessage("No offer found for ${plan.productId}")
                .build()

        val productDetailsParams = listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(productDetails)
                .setOfferToken(offerToken)
                .build()
        )

        val flowBuilder = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(productDetailsParams)

        // If the user already has an active subscription, pass the old purchase token so
        // Play can cancel it and prorate correctly (monthly → annual upgrade).
        val oldToken = subscriptionStore.activePurchaseToken
        if (oldToken != null) {
            val updateParams = BillingFlowParams.SubscriptionUpdateParams.newBuilder()
                .setOldPurchaseToken(oldToken)
                .setSubscriptionReplacementMode(
                    BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.CHARGE_PRORATED_PRICE
                )
                .build()
            flowBuilder.setSubscriptionUpdateParams(updateParams)
        }

        return client.launchBillingFlow(activity, flowBuilder.build())
    }

    // ── Internal helpers ─────────────────────────────────────────────────────

    private suspend fun queryProductDetails(client: BillingClient, plan: Plan): ProductDetails? =
        suspendCancellableCoroutine { cont ->
            val params = QueryProductDetailsParams.newBuilder()
                .setProductList(
                    listOf(
                        QueryProductDetailsParams.Product.newBuilder()
                            .setProductId(plan.productId)
                            .setProductType(BillingClient.ProductType.SUBS)
                            .build()
                    )
                )
                .build()

            client.queryProductDetailsAsync(params) { result, details ->
                cont.resume(if (result.responseCode == BillingClient.BillingResponseCode.OK) details.firstOrNull() else null)
            }
        }

    private suspend fun restorePurchases() {
        val client = billingClient ?: return
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        client.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                scope.launch { handlePurchases(purchases) }
            }
        }
    }

    private suspend fun handlePurchases(purchases: List<Purchase>) {
        var hasActiveSub = false

        for (purchase in purchases) {
            if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                val isOurProduct = purchase.products.any { productId ->
                    Plan.entries.any { it.productId == productId }
                }
                if (isOurProduct) {
                    hasActiveSub = true

                    // Record which plan is active and persist the purchase token for future upgrades.
                    val activePlan = purchase.products.firstNotNullOfOrNull { productId ->
                        Plan.entries.firstOrNull { it.productId == productId }
                    }
                    if (activePlan != null) {
                        subscriptionStore.setSubscriptionPlan(
                            if (activePlan == Plan.ANNUAL) "annual" else "monthly"
                        )
                    }
                    subscriptionStore.activePurchaseToken = purchase.purchaseToken

                    // Acknowledge if not already done
                    if (!purchase.isAcknowledged) {
                        val ackParams = AcknowledgePurchaseParams.newBuilder()
                            .setPurchaseToken(purchase.purchaseToken)
                            .build()
                        billingClient?.acknowledgePurchase(ackParams) { result ->
                            Log.d(TAG, "Acknowledge result: ${result.responseCode}")
                        }
                    }

                    // Validate server-side before granting Pro
                    val verified = verifyWithServer(purchase.purchaseToken, activePlan?.productId ?: "")
                    if (!verified) hasActiveSub = false
                }
            }
        }

        subscriptionStore.setIsPro(hasActiveSub)
        if (hasActiveSub) {
            if (!subscriptionStore.hasUsedTrial) {
                // First-ever activation — record trial start and schedule the Day-12 reminder.
                subscriptionStore.markTrialUsed()
                NotificationService.scheduleTrialEndReminder(context, subscriptionStore.trialStartEpochMs)
            } else {
                // Already had a trial → user converted to paid; suppress the reminder.
                NotificationService.cancelTrialEndReminder(context)
            }
        } else {
            subscriptionStore.setSubscriptionPlan(null)
            subscriptionStore.activePurchaseToken = null
        }
        Log.d(TAG, "Subscription status updated: isPro=$hasActiveSub, plan=${subscriptionStore.subscriptionPlan.value}")
    }

    /**
     * Calls the Firebase Cloud Function `verifyPlayPurchase` to validate the
     * purchase token against the Google Play Developer API server-side.
     * Returns true if the subscription is active and genuine.
     * Falls back to true on network error so a connectivity blip doesn't revoke Pro.
     */
    private suspend fun verifyWithServer(purchaseToken: String, productId: String): Boolean {
        val uid = Firebase.auth.currentUser?.uid ?: return false
        return try {
            val result = Firebase.functions
                .getHttpsCallable("verifyPlayPurchase")
                .call(mapOf("purchaseToken" to purchaseToken, "productId" to productId, "uid" to uid))
                .await()
            @Suppress("UNCHECKED_CAST")
            (result.data as? Map<String, Any>)?.get("isPro") as? Boolean ?: false
        } catch (e: Exception) {
            Log.w(TAG, "Server verification failed — granting Pro optimistically: ${e.message}")
            true  // network error: don't punish genuine subscribers
        }
    }

    companion object {
        private const val TAG = "BillingService"
    }
}
