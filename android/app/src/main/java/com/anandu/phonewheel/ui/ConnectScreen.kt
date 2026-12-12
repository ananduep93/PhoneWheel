package com.anandu.phonewheel.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anandu.phonewheel.FoundLaptop
import com.anandu.phonewheel.NetLink
import com.anandu.phonewheel.PairResult
import com.anandu.phonewheel.Protocol
import com.anandu.phonewheel.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetAddress

/** First screen: find the laptop on your Wi-Fi and type the code it shows. */
@Composable
fun ConnectScreen(net: NetLink, settings: SettingsStore, onPaired: () -> Unit) {
  val scope = rememberCoroutineScope()
  var searching by remember { mutableStateOf(false) }
  var laptops by remember { mutableStateOf<List<FoundLaptop>>(emptyList()) }
  var chosen by remember { mutableStateOf<FoundLaptop?>(null) }
  var manualIp by remember { mutableStateOf(settings.lastLaptopIp) }
  var code by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  var message by remember { mutableStateOf<String?>(null) }

  fun search() {
    if (searching) return
    searching = true
    message = null
    scope.launch {
      val found = runCatching { net.discover() }.getOrDefault(emptyList())
      laptops = found
      if (found.size == 1) chosen = found.first()
      if (found.isEmpty()) {
        message = "No laptop answered. Check that PhoneWheel Helper is open and both are on the same Wi-Fi, " +
          "or type the laptop's address below."
      }
      searching = false
    }
  }

  LaunchedEffect(Unit) { search() }

  Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Row(
      modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 20.dp),
      horizontalArrangement = Arrangement.spacedBy(32.dp),
    ) {
      // Left: laptops found on the Wi-Fi
      Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Text("PhoneWheel", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(
          "Open PhoneWheel Helper on your laptop. Your phone and laptop need to be on the same Wi-Fi.",
          color = Color(0xFFB8C0CC), fontSize = 14.sp,
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          OutlinedButton(onClick = { search() }, enabled = !searching) { Text("Search again") }
          if (searching) {
            Spacer(Modifier.width(12.dp))
            CircularProgressIndicator(modifier = Modifier.height(24.dp).width(24.dp), strokeWidth = 3.dp)
            Spacer(Modifier.width(8.dp))
            Text("Looking for your laptop…", color = Color(0xFFB8C0CC))
          }
        }
        Spacer(Modifier.height(12.dp))
        laptops.forEach { l ->
          val selected = chosen?.address == l.address
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (selected) Color(0xFF2A1A10) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color(0xFF2A303A)),
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { chosen = l },
          ) {
            Column(Modifier.padding(14.dp)) {
              Text(l.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Color.White)
              Text(l.ip, color = Color(0xFF8A93A0), fontSize = 13.sp)
            }
          }
        }
        Spacer(Modifier.height(12.dp))
        Text("Or type the laptop's address (the helper shows it):", color = Color(0xFFB8C0CC), fontSize = 13.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = manualIp,
            onValueChange = { manualIp = it.filter { c -> c.isDigit() || c == '.' }.take(15) },
            singleLine = true,
            placeholder = { Text("192.168.1.10") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
          )
          Spacer(Modifier.width(8.dp))
          OutlinedButton(onClick = {
            scope.launch {
              val addr = withContext(Dispatchers.IO) {
                runCatching { InetAddress.getByName(manualIp.trim()) }.getOrNull()
              }
              if (addr == null || manualIp.isBlank()) {
                message = "That address doesn't look right."
              } else {
                chosen = FoundLaptop("Laptop at ${manualIp.trim()}", addr, Protocol.CONTROL_PORT)
                message = null
              }
            }
          }) { Text("Use") }
        }
      }

      // Right: pairing code
      Column(
        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
      ) {
        Spacer(Modifier.height(24.dp))
        Text(
          chosen?.let { "Connect to ${it.name}" } ?: "Pick your laptop",
          fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
        )
        Spacer(Modifier.height(8.dp))
        Text("Type the 6-digit code shown in PhoneWheel Helper.", color = Color(0xFFB8C0CC), fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
          value = code,
          onValueChange = { code = it.filter(Char::isDigit).take(6) },
          singleLine = true,
          label = { Text("Pairing code") },
          textStyle = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 6.sp),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        Button(
          onClick = {
            val target = chosen ?: return@Button
            busy = true
            message = null
            scope.launch {
              when (val r = net.pair(target, code)) {
                PairResult.Ok -> {
                  settings.lastLaptopIp = target.ip
                  onPaired()
                }
                is PairResult.WrongCode -> message = "Wrong code. ${r.triesLeft} tries left before the laptop makes a new one."
                PairResult.Locked -> message = "Too many wrong codes. The laptop now shows a new code."
                PairResult.NoAnswer -> message = "The laptop didn't answer. Check the helper is open and Windows Firewall allows it (see the README)."
                is PairResult.Failed -> message = "Couldn't connect: ${r.message}"
              }
              busy = false
            }
          },
          enabled = chosen != null && code.length == 6 && !busy,
          modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(if (busy) "Connecting…" else "Connect and drive", fontSize = 17.sp) }
        message?.let {
          Spacer(Modifier.height(12.dp))
          Text(
            it,
            color = Color(0xFFFFB4A0),
            fontSize = 14.sp,
            modifier = Modifier.background(Color(0x33FF5A36), RoundedCornerShape(8.dp)).padding(10.dp),
          )
        }
      }
    }
  }
}
