package com.example.data.firebase

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

/**
 * Logs only generic operation and error classification. Never log paths, auth identities,
 * provider information, backend messages or throwable contents.
 */
fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val safeCode = (rootError as? FirebaseFirestoreException)?.code?.name ?: "OTHER"
    val safeSummary = "Firestore operation failed (operation=${operationType.value}, code=$safeCode)"
    Log.e("FirestoreError", safeSummary)
    return safeSummary
}
