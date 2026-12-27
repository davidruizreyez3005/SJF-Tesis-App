package mx.sjf.tesis.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import mx.sjf.tesis.R

/**
 * Marca de la app: una balanza cuyo brazo es un libro abierto, igual que el
 * ícono. Va en dos piezas para que las páginas tomen el color del tema.
 */
@Composable
fun BrandMark(modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Box(modifier.size(size)) {
        Icon(
            painterResource(R.drawable.marca_balanza), null,
            tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.fillMaxSize()
        )
        Icon(
            painterResource(R.drawable.marca_paginas), null,
            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxSize()
        )
    }
}
