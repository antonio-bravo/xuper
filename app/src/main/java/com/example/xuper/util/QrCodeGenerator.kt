package com.example.xuper.util

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

class QrMatrix(
    val size: Int,
    private val modules: BooleanArray
) {
    init {
        require(size > 0 && modules.size == size * size) {
            "Invalid QR matrix dimensions: size=$size, modules=${modules.size}"
        }
    }

    operator fun get(x: Int, y: Int): Boolean {
        return modules[y * size + x]
    }

    fun darkModuleCount(): Int = modules.count { it }
}

object QrCodeGenerator {
    fun encodeQrMatrix(content: String, sizeHint: Int = 0): QrMatrix {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val bitMatrix = QRCodeWriter().encode(
            content,
            BarcodeFormat.QR_CODE,
            sizeHint,
            sizeHint,
            hints
        )
        val width = bitMatrix.width
        val height = bitMatrix.height
        val size = maxOf(width, height)
        val modules = BooleanArray(size * size)
        for (y in 0 until height) {
            for (x in 0 until width) {
                modules[y * size + x] = bitMatrix.get(x, y)
            }
        }
        return QrMatrix(size = size, modules = modules)
    }
}

@Composable
fun QrCodeBox(
    content: String,
    modifier: Modifier = Modifier,
    moduleColor: Color = Color.Black,
    backgroundColor: Color = Color.White
) {
    val matrix = remember(content) {
        QrCodeGenerator.encodeQrMatrix(content)
    }

    Box(
        modifier = modifier
            .background(backgroundColor, shape = RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val moduleSize = minOf(size.width, size.height) / matrix.size.toFloat()
            val offsetX = (size.width - moduleSize * matrix.size) / 2f
            val offsetY = (size.height - moduleSize * matrix.size) / 2f

            for (y in 0 until matrix.size) {
                for (x in 0 until matrix.size) {
                    if (matrix[x, y]) {
                        drawRect(
                            color = moduleColor,
                            topLeft = Offset(offsetX + x * moduleSize, offsetY + y * moduleSize),
                            size = Size(moduleSize + 0.5f, moduleSize + 0.5f)
                        )
                    }
                }
            }
        }
    }
}
