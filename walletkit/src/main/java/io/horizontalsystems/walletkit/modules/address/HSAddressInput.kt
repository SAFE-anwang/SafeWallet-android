package io.horizontalsystems.walletkit.modules.address

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import io.horizontalsystems.marketkit.models.TokenQuery
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.entities.Address
import io.horizontalsystems.walletkit.modules.contacts.ChooseContactPage
import io.horizontalsystems.walletkit.modules.nav3.HSNavigation
import io.horizontalsystems.walletkit.ui.compose.components.FormsInputAddress
import io.horizontalsystems.walletkit.ui.compose.components.TextPreprocessor
import io.horizontalsystems.walletkit.ui.compose.components.TextPreprocessorImpl

@Composable
fun HSAddressInput(
    modifier: Modifier = Modifier,
    initial: Address? = null,
    tokenQuery: TokenQuery,
    coinCode: String,
    error: Throwable? = null,
    textPreprocessor: TextPreprocessor = TextPreprocessorImpl,
    navigation: HSNavigation? = null,
    onError: ((Throwable?) -> Unit)? = null,
    onValueChange: ((Address?) -> Unit)? = null,
) {
    val viewModel = viewModel<AddressViewModel>(
        factory = AddressInputModule.FactoryToken(tokenQuery, coinCode, initial),
        key = "address_view_model_${tokenQuery.id}"
    )

    HSAddressInput(
        modifier = modifier,
        viewModel = viewModel,
        error = error,
        textPreprocessor = textPreprocessor,
        navigation = navigation,
        onError = onError,
        onValueChange = onValueChange
    )
}

@Composable
fun HSAddressInput(
    modifier: Modifier = Modifier,
    viewModel: AddressViewModel,
    error: Throwable? = null,
    textPreprocessor: TextPreprocessor = TextPreprocessorImpl,
    navigation: HSNavigation? = null,
    onError: ((Throwable?) -> Unit)? = null,
    onValueChange: ((Address?) -> Unit)? = null,
) {
    LaunchedEffect(error) {
        viewModel.onAddressError(error)
    }

    LaunchedEffect(viewModel.address) {
        onValueChange?.invoke(viewModel.address)
    }

    LaunchedEffect(viewModel.inputState) {
        onError?.invoke(viewModel.inputState?.errorOrNull)
    }

    if (navigation != null) {
        val openChooseContact = navigation.slideFromRightForResult<ChooseContactPage.Result>(
            { ChooseContactPage(viewModel.blockchainType) }
        ) {
            viewModel.parseText(textPreprocessor.process(it.address))
        }
        FormsInputAddress(
            modifier = modifier,
            value = viewModel.value,
            hint = stringResource(id = R.string.Send_Hint_Address),
            state = viewModel.inputState,
            textPreprocessor = textPreprocessor,
            onChooseContact = openChooseContact.takeIf { viewModel.hasContacts() },
        ) {
            viewModel.parseText(it)
        }
    } else {
        FormsInputAddress(
            modifier = modifier,
            value = viewModel.value,
            hint = stringResource(id = R.string.Send_Hint_Address),
            state = viewModel.inputState,
            textPreprocessor = textPreprocessor,
        ) {
            viewModel.parseText(it)
        }
    }
}
