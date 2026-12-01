package io.horizontalsystems.walletkit.modules.dapp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.findNavController
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.*
import io.horizontalsystems.walletkit.entities.ViewState
import io.horizontalsystems.walletkit.modules.coin.overview.ui.Loading
import io.horizontalsystems.walletkit.modules.nav3.HSNavigation
import io.horizontalsystems.walletkit.modules.theme.ThemeType
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.HSSwipeRefresh
import io.horizontalsystems.walletkit.ui.compose.components.*
import io.horizontalsystems.walletkit.uiv3.components.tabs.TabItem
import io.horizontalsystems.walletkit.uiv3.components.tabs.TabsTop
import io.horizontalsystems.walletkit.uiv3.components.tabs.TabsTopType

@Composable
fun DAppFragment2(navigation: HSNavigation) {
    val view = LocalView.current
    val navController = remember(view) { view.findNavController() }
    DAppFragment2(navController = navController)
}

@Composable
fun DAppFragment2(
    navController: NavController,
    viewModel: DAppViewModel = viewModel(factory = DAppModule.Factory())
) {
    val isRefreshing by viewModel.syncingLiveData.observeAsState(false)
    val viewState by viewModel.viewState.observeAsState()
    val viewItems by viewModel.dAppList.observeAsState()
    val filterTypes by viewModel.filterTypesLiveData.observeAsState()
    val selectedFilter = filterTypes?.firstOrNull { it.selected }?.item ?: FilterDAppType.ALL

    Column(modifier = Modifier.fillMaxSize()) {
        CellSingleLineLawrenceSection {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        navController.slideFromRight(
                            R.id.dappBrowseFragment,
                            DAppBrowseFragment.Input("", "", true)
                        )
                    },
                verticalArrangement = Arrangement.Center
            ) {
                body_leah(
                    text = stringResource(R.string.Access_Websites_Input_Hint),
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }

        filterTypes?.let { types ->
            FilterTypeTabs(
                filterTypes = types,
                onDAppTypeClick = { viewModel.setFilterDAppType(it) },
                scrollToTopAfterUpdate = { }
            )
        }

        HSSwipeRefresh(
            refreshing = isRefreshing,
            modifier = Modifier.weight(1f),
            onRefresh = { viewModel.refresh() }
        ) {
            // Do NOT Crossfade on selectedFilter — that remounts the list before
            // filtered LiveData arrives and leaves ETH/BSC/SAFE tabs blank.
            Box(modifier = Modifier.fillMaxSize()) {
                when (val state = viewState) {
                    ViewState.Loading -> {
                        val grouped = viewItems
                        if (!grouped.isNullOrEmpty()) {
                            key(selectedFilter) {
                                DAppGroupedList(grouped, viewModel, navController)
                            }
                        } else {
                            Loading()
                        }
                    }
                    is ViewState.Error -> {
                        if (viewItems.isNullOrEmpty()) {
                            ListErrorView(
                                stringResource(R.string.SyncError),
                                viewModel::onErrorClick
                            )
                        } else {
                            key(selectedFilter) {
                                DAppGroupedList(viewItems!!, viewModel, navController)
                            }
                        }
                    }
                    ViewState.Success -> {
                        val grouped = viewItems
                        if (grouped.isNullOrEmpty()) {
                            ListEmptyView(
                                text = stringResource(R.string.DApp_Search_no_data),
                                icon = R.drawable.ic_no_data
                            )
                        } else {
                            key(selectedFilter) {
                                DAppGroupedList(grouped, viewModel, navController)
                            }
                        }
                    }
                    null -> {}
                }
            }
        }
    }
}

@Composable
private fun DAppGroupedList(
    grouped: Map<String, List<DAppItem>>,
    viewModel: DAppViewModel,
    navController: NavController
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ComposeAppTheme.colors.lawrence),
        // Main bottom NavigationBar is 56.dp and overlays Market content; keep last row clear.
        contentPadding = PaddingValues(bottom = 72.dp)
    ) {
        grouped.keys.forEach { section ->
            item(key = "header_$section") {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 15.dp, end = 12.dp),
                    text = section,
                    style = ComposeAppTheme.typography.headline2,
                    color = ComposeAppTheme.colors.grey
                )
            }

            itemsIndexed(
                items = grouped[section].orEmpty(),
                key = { index, item ->
                    // Index guarantees uniqueness when API rows share null type/dlink/name
                    "$section|$index|${item.type.orEmpty()}|${item.chainId.orEmpty()}|${item.dlink.orEmpty()}|${item.name.orEmpty()}"
                }
            ) { _, postItem ->
                CellItems(
                    dappItem = postItem,
                    viewModel = viewModel
                ) {
                    navController.slideFromRight(
                        R.id.dappBrowseFragment,
                        DAppBrowseFragment.Input(
                            postItem.dlink.orEmpty(),
                            postItem.name.orEmpty()
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterTypeTabs(
    filterTypes: List<Filter<FilterDAppType>>,
    onDAppTypeClick: (FilterDAppType) -> Unit,
    scrollToTopAfterUpdate: () -> Unit
) {
    val tabItems = filterTypes.map {
        TabItem(stringResource(it.item.title), it.selected, it.item)
    }

    TabsTop(TabsTopType.Scrolled, tabItems) { dAppType ->
        onDAppTypeClick.invoke(dAppType)
        scrollToTopAfterUpdate.invoke()
    }
}

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun CellItems(
    dappItem: DAppItem,
    viewModel: DAppViewModel? = null,
    onClick: () -> Unit
) {
    val clickableModifier = Modifier.clickable {
        onClick.invoke()
    }
    // For Safe4 chain DApps, prefer cached logo from contract over gitUrl
    val iconUrl = if (dappItem.type == "SAFE" && !dappItem.chainId.isNullOrEmpty()) {
        viewModel?.getChainDAppLogoPath(dappItem.chainId)?.let { "file://$it" } ?: dappItem.icon
    } else {
        dappItem.icon
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .then(clickableModifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HsImage(
                url = iconUrl,
                placeholder = dappItem.iconPlaceholder,
                modifier = Modifier.size(24.dp)
            )

            Column(
                modifier = Modifier
                    .wrapContentHeight()
                    .weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    modifier = Modifier
                        .padding(start = 12.dp, end = 12.dp, top = 5.dp),
                    text = dappItem.name.orEmpty(),
                    style = ComposeAppTheme.typography.body,
                    color = ComposeAppTheme.colors.grey
                )
                Spacer(modifier = Modifier.height(3.dp))

                var desc = if (App.languageManager.currentLanguageName.contains("中文"))
                    dappItem.desc else dappItem.descEN
                if (desc == null) {
                    desc = dappItem.desc ?: dappItem.descEN
                }
                desc?.let {
                    Text(
                        modifier = Modifier
                            .padding(start = 12.dp, bottom = 12.dp),
                        text = it,
                        style = ComposeAppTheme.typography.caption,
                        color = ComposeAppTheme.colors.grey
                    )
                }

                if (!dappItem.keywords.isNullOrBlank()) {
                    val chips = dappItem.keywords.split("|").filter { it.isNotBlank() }
                    Row(
                        modifier = Modifier
                            .padding(start = 12.dp, bottom = 12.dp, end = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        chips.forEach { keyword ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ComposeAppTheme.colors.lawrence,
                                border = BorderStroke(1.dp, ComposeAppTheme.colors.steel20)
                            ) {
                                Text(
                                    text = keyword.trim(),
                                    style = ComposeAppTheme.typography.micro,
                                    color = ComposeAppTheme.colors.grey,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        Divider(
            thickness = 0.5.dp,
            color = if (App.localStorage.currentTheme == ThemeType.Blue)
                ComposeAppTheme.colors.elenaD
            else
                ComposeAppTheme.colors.steel10,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
