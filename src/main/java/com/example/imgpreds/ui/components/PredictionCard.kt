package com.example.imgpreds.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PredictionCard(label: String, confidence: Float) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(8.dp)
    ) {
        Text(
            text = "$label  ${(confidence * 100).toInt()}%",
            modifier = Modifier.padding(16.dp),
            fontSize = 18.sp
        )
    }
}
