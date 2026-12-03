package com.clevertap.android.sdk.profile.traversal

import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Constants
import kotlin.math.min
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Handles array-specific operations: ARRAY_ADD, ARRAY_REMOVE, GET, UPDATE, and array element processing. Supports both
 * simple array operations and complex element-wise operations.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class ArrayOperationHandler(private val changeTracker: ProfileChangeTracker) {

    /**
     * Handles all array operations based on the operation type.
     *
     * @param parentJson The parent JSON object containing the array
     * @param key The key of the array in the parent
     * @param oldArray The existing array
     * @param newArray The array with operation parameters
     * @param currentPath The dot-notation path
     * @param changes The map to accumulate changes in
     * @param operation The profile operation type
     * @param recursiveTraversal Function to recursively apply operation to nested objects
     */
    @Throws(JSONException::class)
    fun handleArrayOperation(
        parentJson: JSONObject,
        key: String,
        oldArray: JSONArray,
        newArray: JSONArray,
        currentPath: String,
        changes: MutableMap<String, ProfileChange>,
        operation: ProfileOperation,
        recursiveTraversal: (JSONObject, JSONObject?, String, MutableMap<String, ProfileChange>) -> Unit,
    ) {
        if (newArray.length() == 0) {
            return
        }

        when (operation) {
            ProfileOperation.ARRAY_ADD ->
                handleArrayAdd(oldArray = oldArray, newArray = newArray, path = currentPath, changes = changes)
            ProfileOperation.ARRAY_REMOVE ->
                handleArrayRemove(
                    parentJson = parentJson,
                    key = key,
                    oldArray = oldArray,
                    newArray = newArray,
                    path = currentPath,
                    changes = changes,
                )

            ProfileOperation.GET ->
                getArrayElements(
                    oldArray = oldArray,
                    newArray = newArray,
                    basePath = currentPath,
                    changes = changes,
                    recursiveTraversal = recursiveTraversal,
                )

            ProfileOperation.UPDATE ->
                handleArrayReplacement(
                    parentJson = parentJson,
                    key = key,
                    oldArray = oldArray,
                    newArray = newArray,
                    path = currentPath,
                    changes = changes,
                )

            ProfileOperation.INCREMENT,
            ProfileOperation.DECREMENT ->
                processArrayElements(
                    oldArray = oldArray,
                    newArray = newArray,
                    basePath = currentPath,
                    changes = changes,
                    operation = operation,
                    recursiveTraversal = recursiveTraversal,
                )

            else -> {}
        }
    }

    /** Adds string values to array (allows duplicates). */
    private fun handleArrayAdd(
        oldArray: JSONArray,
        newArray: JSONArray,
        path: String,
        changes: MutableMap<String, ProfileChange>,
    ) {
        val oldArrayCopy = oldArray.deepCopy()
        var modified = false

        for (i in 0 until newArray.length()) {
            val item = newArray.get(i)
            if (item is String) {
                oldArray.put(item)
                modified = true
            }
        }

        if (modified) {
            changeTracker.recordChange(path = path, oldValue = oldArrayCopy, newValue = oldArray, changes = changes)
        }
    }

    /** Replaces the entire array with new array for UPDATE operation. */
    private fun handleArrayReplacement(
        parentJson: JSONObject,
        key: String,
        oldArray: JSONArray,
        newArray: JSONArray,
        path: String,
        changes: MutableMap<String, ProfileChange>,
    ) {
        // Only record change if arrays are different
        if (!JsonComparisonUtils.areEqual(oldArray, newArray)) {
            parentJson.put(key, newArray)
            changeTracker.recordChange(path = path, oldValue = oldArray, newValue = newArray, changes = changes)
        }
    }

    /** Removes string values from array. */
    private fun handleArrayRemove(
        parentJson: JSONObject,
        key: String,
        oldArray: JSONArray,
        newArray: JSONArray,
        path: String,
        changes: MutableMap<String, ProfileChange>,
    ) {
        val oldArrayCopy = oldArray.deepCopy()
        val resultArray = JSONArray()
        var modified = false

        for (i in 0 until oldArray.length()) {
            val item = oldArray.get(i)
            if (item is String && newArray.containsString(item)) {
                modified = true
            } else {
                resultArray.put(item)
            }
        }

        if (modified) {
            parentJson.put(key, resultArray)
            changeTracker.recordChange(path = path, oldValue = oldArrayCopy, newValue = resultArray, changes = changes)
        }
    }

    /**
     * Processes array elements individually for INCREMENT/DECREMENT operations. Handles objects, numbers, and simple
     * values differently based on operation.
     */
    private fun processArrayElements(
        oldArray: JSONArray,
        newArray: JSONArray,
        basePath: String,
        changes: MutableMap<String, ProfileChange>,
        operation: ProfileOperation,
        recursiveTraversal: (JSONObject, JSONObject?, String, MutableMap<String, ProfileChange>) -> Unit,
    ) {
        val oldArrayCopy = oldArray.deepCopy()
        var arrayModified = false

        val arrayLength = min(oldArray.length(), newArray.length())

        for (i in 0 until arrayLength) {
            val elementModified =
                processArrayElement(
                    oldArray = oldArray,
                    newArray = newArray,
                    i = i,
                    operation = operation,
                    recursiveTraversal = recursiveTraversal,
                )
            if (elementModified) {
                arrayModified = true
            }
        }

        if (arrayModified) {
            changeTracker.recordChange(path = basePath, oldValue = oldArrayCopy, newValue = oldArray, changes = changes)
        }
    }

    /**
     * Applies [operation] to the element at [i]: nested objects are traversed, numbers are updated in place in
     * [oldArray]; anything else is left alone.
     *
     * @return true if the element changed
     */
    private fun processArrayElement(
        oldArray: JSONArray,
        newArray: JSONArray,
        i: Int,
        operation: ProfileOperation,
        recursiveTraversal: (JSONObject, JSONObject?, String, MutableMap<String, ProfileChange>) -> Unit,
    ): Boolean {
        val oldElement = oldArray.get(i)
        val newElement = newArray.get(i)

        return when {
            oldElement is JSONObject && newElement is JSONObject -> {
                val elementChanges = mutableMapOf<String, ProfileChange>()
                recursiveTraversal(oldElement, newElement, "", elementChanges)
                elementChanges.isNotEmpty()
            }
            oldElement is Number && newElement is Number -> {
                val result = applyNumberOperation(oldElement, newElement, operation)
                if (!JsonComparisonUtils.areEqual(oldElement, result)) {
                    oldArray.put(i, result)
                    true
                } else {
                    false
                }
            }
            else -> false
        }
    }

    /** Applies arithmetic operation to numbers. Only called for INCREMENT/DECREMENT operations. */
    private fun applyNumberOperation(
        oldValue: Number,
        newValue: Number,
        operation: ProfileOperation,
    ): Number {
        return if (operation == ProfileOperation.INCREMENT) {
            NumberOperationUtils.addNumbers(oldValue, newValue)
        } else {
            NumberOperationUtils.subtractNumbers(oldValue, newValue)
        }
    }

    /**
     * Gets array elements for GET operation without modifying the array. Reports each accessed element with
     * "__CLEVERTAP_GET__" as the new value.
     */
    private fun getArrayElements(
        oldArray: JSONArray,
        newArray: JSONArray,
        basePath: String,
        changes: MutableMap<String, ProfileChange>,
        recursiveTraversal: (JSONObject, JSONObject?, String, MutableMap<String, ProfileChange>) -> Unit,
    ) {
        for (i in 0 until newArray.length()) {
            if (i >= oldArray.length()) {
                // Index out of bounds - skip
                continue
            }

            val oldElement = oldArray.get(i)
            val newElement = newArray.get(i)
            val elementPath = "$basePath[$i]"

            when {
                oldElement is JSONObject && newElement is JSONObject -> {
                    // Recurse into nested objects
                    recursiveTraversal(oldElement, newElement, elementPath, changes)
                }
                else -> {
                    // Report the element value without modification
                    changes[elementPath] = ProfileChange(oldElement, Constants.GET_MARKER)
                }
            }
        }
    }
}
