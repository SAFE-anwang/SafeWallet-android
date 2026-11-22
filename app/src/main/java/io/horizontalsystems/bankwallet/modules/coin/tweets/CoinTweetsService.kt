package io.horizontalsystems.bankwallet.modules.coin.tweets

import io.horizontalsystems.bankwallet.core.providers.safeTwitterUser
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.managers.MarketKitWrapper
import io.horizontalsystems.walletkit.core.subscribeIO
import io.horizontalsystems.bankwallet.entities.DataState
import io.horizontalsystems.marketkit.SafeExtend.isSafeCoin
import io.horizontalsystems.marketkit.models.LinkType
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.subjects.BehaviorSubject
import kotlinx.coroutines.runBlocking

class CoinTweetsService(
    private val coinUid: String,
    private val twitterProvider: TweetsProvider,
    private val marketKit: MarketKitWrapper,
) {
    private val disposables = CompositeDisposable()

    private val stateSubject = BehaviorSubject.create<DataState<List<Tweet>>>()
    val stateObservable: Observable<DataState<List<Tweet>>>
        get() = stateSubject

    val username: String? get() = user?.username
    private var user: TwitterUser? = null

    fun start() {
        fetch()
    }

    fun refresh() {
        fetch()
    }

    fun stop() {
        disposables.clear()
    }

    private fun fetch() {
        val tmpUser = user

        val twitterUserSingle = if (tmpUser != null) {
            Single.just(tmpUser)
        } else {
            val tmpCoinUid = if (coinUid == "custom_safe-erc20-SAFE") "safe-coin" else coinUid
            if (tmpCoinUid.isSafeCoin()) {
                val username = App.appConfigProvider.safeTwitterUser

                if (username.isNullOrBlank()) {
                    Single.error(TweetsProvider.UserNotFound())
                } else {
                    twitterProvider.userByUsernameSingle(username)
                        .doOnSuccess {
                            user = it
                        }
                }
            } else {
                Single.fromCallable {
                    runBlocking {
                        marketKit.marketInfoOverviewSingle(
                            tmpCoinUid,
                            "USD",
                            "en",
                            App.roiManager.getSelectedCoins().map { it.uid },
                            App.roiManager.getSelectedPeriods(),
                        )
                    }
                }.flatMap { overview ->
                        val username =
                            if (coinUid.isSafeCoin() || coinUid == "custom_safe-erc20-SAFE") App.appConfigProvider.safeTwitterUser else overview.links[LinkType.Twitter]

                        if (username.isNullOrBlank()) {
                            Single.error(TweetsProvider.UserNotFound())
                        } else {
                            twitterProvider.userByUsernameSingle(username)
                        }
                    }
                    .doOnSuccess {
                        user = it
                    }
            }
        }

        twitterUserSingle
            .flatMap {
                twitterProvider.tweetsSingle(it)
            }
            .subscribeIO(
                {
                    stateSubject.onNext(DataState.Success(it))
                },
                {
                    stateSubject.onNext(DataState.Error(it))
                })
            .let {
                disposables.add(it)
            }
    }
}


