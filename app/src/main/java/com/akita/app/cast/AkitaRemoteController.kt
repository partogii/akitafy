package com.akita.app.cast

import com.google.firebase.database.FirebaseDatabase

class AkitaRemoteController(private val db: FirebaseDatabase = FirebaseDatabase.getInstance()) {
    fun sendCommand(pairingCode: String, command: String) {
        db.reference.child("akita_remote").child(pairingCode).child("command").setValue(command)
    }
}
