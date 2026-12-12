package com.akita.app.ui.screens.snake

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.random.Random

private const val GRID = 20

@Composable
fun SnakeGameScreen(onClose: () -> Unit) {
    var snake by remember { mutableStateOf(listOf(Pair(5, 5))) }
    var direction by remember { mutableStateOf(Pair(1, 0)) }
    var food by remember { mutableStateOf(Pair(Random.nextInt(GRID), Random.nextInt(GRID))) }
    var score by remember { mutableStateOf(0) }
    var gameOver by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var tickMs by remember { mutableStateOf(150L) }

    LaunchedEffect(gameOver, paused) {
        if (gameOver || paused) return@LaunchedEffect
        while (!gameOver && !paused) {
            delay(tickMs)
            val head = snake.first()
            val newHead = Pair(
                (head.first + direction.first + GRID) % GRID,
                (head.second + direction.second + GRID) % GRID,
            )
            if (newHead in snake) {
                gameOver = true
                break
            }
            val newSnake = listOf(newHead) + snake
            if (newHead == food) {
                score++
                food = Pair(Random.nextInt(GRID), Random.nextInt(GRID))
                if (score % 5 == 0) tickMs = (tickMs - 10).coerceAtLeast(80)
            } else {
                snake = newSnake.dropLast(1)
                continue
            }
            snake = newSnake
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0F0C))
            .pointerInput(Unit) {
                detectDragGestures { _, dragAmount ->
                    if (kotlin.math.abs(dragAmount.x) > kotlin.math.abs(dragAmount.y)) {
                        direction = if (dragAmount.x > 0) Pair(1, 0) else Pair(-1, 0)
                    } else {
                        direction = if (dragAmount.y > 0) Pair(0, 1) else Pair(0, -1)
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cell = size.width / GRID
            // grid
            for (i in 0..GRID) {
                drawLine(Color(0xFF1A221C), Offset(i * cell, 0f), Offset(i * cell, size.height), 1f)
                drawLine(Color(0xFF1A221C), Offset(0f, i * cell), Offset(size.width, i * cell), 1f)
            }
            // food
            drawCircle(Color(0xFF1DB954), radius = cell * 0.4f, center = Offset(food.first * cell + cell / 2, food.second * cell + cell / 2))
            // snake
            snake.forEachIndexed { idx, seg ->
                val color = if (idx == 0) Color(0xFF1DB954) else Color(0xFF1DB954).copy(alpha = 0.6f)
                drawRect(color, Offset(seg.first * cell + 2, seg.second * cell + 2), Size(cell - 4, cell - 4))
            }
        }

        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Score: $score", color = Color.White, style = MaterialTheme.typography.titleMedium)
                Row {
                    TextButton(onClick = { paused = !paused }) { Text(if (paused) "Resume" else "Pause", color = Color.White) }
                    TextButton(onClick = onClose) { Text("Close", color = Color.White) }
                }
            }
            Spacer(Modifier.weight(1f))
            if (gameOver) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Game Over", color = Color.White, style = MaterialTheme.typography.headlineMedium)
                    Text("Score: $score", color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        snake = listOf(Pair(5, 5))
                        direction = Pair(1, 0)
                        food = Pair(Random.nextInt(GRID), Random.nextInt(GRID))
                        score = 0
                        tickMs = 150L
                        gameOver = false
                        paused = false
                    }) { Text("Play Again") }
                }
            }
        }
    }
}
