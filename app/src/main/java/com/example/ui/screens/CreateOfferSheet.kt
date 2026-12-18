package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.OfferCategory
import com.google.android.gms.maps.model.LatLng
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateOfferSheet(
    currentLocation: LatLng?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        description: String,
        category: OfferCategory,
        offeringItem: String,
        seekingItem: String,
        quantityLabel: String,
        latitude: Double,
        longitude: Double
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf("") }
    var offeringItem by remember { mutableStateOf("") }
    var quantityLabel by remember { mutableStateOf("") }
    var seekingItem by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(OfferCategory.PRODUCE) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val pinLocation = currentLocation ?: LatLng(37.7749, -122.4194)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Post a Food or Provisions Offer",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (currentLocation != null) {
                            String.format(
                                Locale.US,
                                "Using your live GPS pin (%.4f, %.4f)",
                                pinLocation.latitude,
                                pinLocation.longitude
                            )
                        } else {
                            "Location permission needed for exact GPS pin; using fallback area pin."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Text(
                text = "Category",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OfferCategory.entries.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        label = { Text(category.shortTag) },
                        modifier = Modifier.testTag("category_chip_${category.name}")
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(80); validationError = null },
                label = { Text("Offer Headline") },
                placeholder = { Text("e.g., Fresh Sourdough & Garden Herbs") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("offer_title_input")
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = offeringItem,
                    onValueChange = { offeringItem = it.take(100); validationError = null },
                    label = { Text("Offering") },
                    placeholder = { Text("e.g., Sourdough loaves") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("offer_offering_input")
                )
                OutlinedTextField(
                    value = quantityLabel,
                    onValueChange = { quantityLabel = it.take(40); validationError = null },
                    label = { Text("Qty") },
                    placeholder = { Text("2 loaves") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("offer_quantity_input")
                )
            }

            OutlinedTextField(
                value = seekingItem,
                onValueChange = { seekingItem = it.take(100); validationError = null },
                label = { Text("Seeking in Return") },
                placeholder = { Text("e.g., Local honey, eggs, or citrus") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("offer_seeking_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(400); validationError = null },
                label = { Text("Notes & Pickup Window") },
                placeholder = { Text("Baked this morning! Available until 6 PM near the park.") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("offer_description_input")
            )

            if (validationError != null) {
                Text(
                    text = validationError ?: "",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    val t = title.trim()
                    val o = offeringItem.trim()
                    val q = quantityLabel.trim()
                    val s = seekingItem.trim()
                    val d = description.trim()
                    when {
                        t.length < 2 -> validationError = "Headline must be at least 2 characters."
                        o.isEmpty() -> validationError = "Please enter what you are offering."
                        q.isEmpty() -> validationError = "Please enter a quantity (e.g., 2 jars)."
                        s.isEmpty() -> validationError = "Please enter what you are seeking."
                        d.length < 2 -> validationError = "Please add brief pickup notes."
                        else -> {
                            onSubmit(
                                t,
                                d,
                                selectedCategory,
                                o,
                                s,
                                q,
                                pinLocation.latitude,
                                pinLocation.longitude
                            )
                        }
                    }
                },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_offer_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Publishing…")
                } else {
                    Text("Publish to 5 km Map")
                }
            }
        }
    }
}
