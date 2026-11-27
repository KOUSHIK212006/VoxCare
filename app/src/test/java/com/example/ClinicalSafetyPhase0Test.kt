package com.example

import com.example.data.ai.ClinicalResponseValidator
import com.example.data.ai.EXACT_MISSING_PLAN_FALLBACK
import com.example.data.ai.VoxAiRepository
import com.example.data.ai.VoxAiProvider
import com.example.data.ai.VoxAiProviderManager
import com.example.data.ai.VoxAiRequest
import com.example.data.firebase.CarePlanServerFreshness
import com.example.data.firebase.ServerConfirmedClinicalPlan
import com.example.data.ai.VoiceHistorySafetyPolicy
import com.example.data.local.OfflineCarePlanCache
import com.example.data.model.CarePlanMeta
import com.example.data.model.CareStep
import com.example.data.model.PlanStatus
import com.example.data.model.PatientProfile
import com.example.data.model.JournalEntry
import com.example.data.model.VoiceMessage
import com.example.data.model.UiState
import com.example.i18n.VoxLanguage
import com.example.viewmodel.ClinicalQnaEligibility
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.google.firebase.Timestamp
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ClinicalSafetyPhase0Test {
    private val source = ClinicalResponseValidator.Evidence("step:1:0", "Keep the dressing dry.")
    private val futureExpiry = System.currentTimeMillis() + 86_400_000L
    private fun eligiblePlan() = CarePlanMeta(
        planStatus = PlanStatus.APPROVED.name,
        clinicianVerified = true,
        sampleData = false,
        expiresAt = Timestamp(Date(futureExpiry))
    )

    private fun contract(answer: String, quote: String = answer, sourceId: String = source.id): String =
        JSONObject()
            .put("answer", answer)
            .put("evidence", JSONArray().put(JSONObject().put("source_id", sourceId).put("quote", quote)))
            .toString()

    @Test
    fun `response contract permits exact supported excerpt only`() {
        val accepted = ClinicalResponseValidator.validate(contract(source.text), listOf(source))
        assertEquals(source.text, accepted?.text)
        assertEquals(listOf(source.id), accepted?.evidenceIds)
    }

    @Test
    fun `response contract rejects unsupported paraphrase dose wrong citation and incomplete output`() {
        assertNull(ClinicalResponseValidator.validate(contract("Change the dressing twice daily."), listOf(source)))
        assertNull(ClinicalResponseValidator.validate(contract("Take 500 mg twice daily."), listOf(source)))
        assertNull(ClinicalResponseValidator.validate(contract(source.text, sourceId = "journal:4"), listOf(source)))
        assertNull(ClinicalResponseValidator.validate("{\"answer\":\"Keep", listOf(source)))
        assertNull(ClinicalResponseValidator.validate(contract(source.text) + "garbage", listOf(source)))
    }

    @Test
    fun `response contract rejects multiple excerpts and extra provider generated fields`() {
        val two = JSONObject(contract(source.text))
        two.getJSONArray("evidence").put(JSONObject().put("source_id", source.id).put("quote", source.text))
        assertNull(ClinicalResponseValidator.validate(two.toString(), listOf(source)))
        assertNull(ClinicalResponseValidator.validate(
            JSONObject(contract(source.text)).put("escalation", false).toString(), listOf(source)
        ))
    }

    @Test
    fun `missing unknown stale sample and unverified plans are ineligible`() {
        val repo = VoxAiRepository()
        assertFalse(repo.isEligibleClinicalPlan(null))
        assertEquals(PlanStatus.UNKNOWN, CarePlanMeta().statusEnum())
        listOf(
            CarePlanMeta(planStatus = "future-status", clinicianVerified = true, sampleData = false),
            CarePlanMeta(planStatus = PlanStatus.EXPIRED.name, clinicianVerified = true, sampleData = false),
            CarePlanMeta(planStatus = PlanStatus.REVOKED.name, clinicianVerified = true, sampleData = false),
            CarePlanMeta(planStatus = PlanStatus.SUPERSEDED.name, clinicianVerified = true, sampleData = false),
            CarePlanMeta(planStatus = PlanStatus.APPROVED.name, clinicianVerified = true, sampleData = true),
            CarePlanMeta(planStatus = PlanStatus.APPROVED.name, clinicianVerified = false, sampleData = false)
        ).forEach { assertFalse("Expected ineligible: $it", repo.isEligibleClinicalPlan(it)) }
        assertTrue(repo.isEligibleClinicalPlan(eligiblePlan(), System.currentTimeMillis()))
    }

    @Test
    fun `assistant returns safe fallback without model generation for every ineligible plan`() = runBlocking {
        val repo = VoxAiRepository()
        val plans = listOf(
            null,
            CarePlanMeta(planStatus = "future-status", clinicianVerified = true, sampleData = false),
            CarePlanMeta(planStatus = PlanStatus.EXPIRED.name, clinicianVerified = true, sampleData = false),
            CarePlanMeta(planStatus = PlanStatus.REVOKED.name, clinicianVerified = true, sampleData = false),
            CarePlanMeta(planStatus = PlanStatus.SUPERSEDED.name, clinicianVerified = true, sampleData = false),
            CarePlanMeta(planStatus = PlanStatus.APPROVED.name, clinicianVerified = true, sampleData = true),
            CarePlanMeta(planStatus = PlanStatus.APPROVED.name, clinicianVerified = false, sampleData = false)
        )
        plans.forEach { plan ->
            val answer = repo.streamGroundedResponse(
                userQuery = "How should I change the dressing?",
                language = VoxLanguage.ENGLISH,
                profile = null,
                carePlanMeta = plan,
                careSteps = listOf(CareStep(instruction = "Use a generic dressing technique.")),
                reminders = emptyList(),
                recentJournal = emptyList(),
                recentHistory = emptyList()
            ).toList().single() as com.example.data.ai.AiResponseChunk.Complete
            if (plan?.statusEnum() == PlanStatus.REVOKED) {
                assertTrue(answer.text.contains("revoked", ignoreCase = true))
            } else {
                assertEquals("I cannot find that information in your approved care plan. Please contact your healthcare professional for clarification.", answer.text)
            }
        }
    }

    @Test
    fun `red flag escalation remains independent of plan availability`() = runBlocking {
        val chunks = VoxAiRepository().streamGroundedResponse(
            userQuery = "I have a fever and pus",
            language = VoxLanguage.ENGLISH,
            profile = null,
            carePlanMeta = null,
            careSteps = emptyList(),
            reminders = emptyList(),
            recentJournal = emptyList(),
            recentHistory = emptyList()
        ).toList()
        assertEquals(1, chunks.size)
        assertTrue((chunks.single() as com.example.data.ai.AiResponseChunk.Complete).escalationAlert)
    }

    @Test
    fun `offline cached revoked and expired plans cannot authorize clinical Q and A but reconnect rechecks approval`() {
        val repo = VoxAiRepository()
        val now = 1_800_000_000_000L
        fun allowed(meta: CarePlanMeta, online: Boolean, cached: Boolean) = ClinicalQnaEligibility.canUse(
            hasValidatedInternet = online,
            isUsingOfflineCache = cached,
            serverPlan = ServerConfirmedClinicalPlan(
                meta = meta,
                steps = listOf(CareStep(instruction = source.text)),
                isServerConfirmed = !cached
            ),
            aiRepository = repo,
            nowMillis = now
        )

        val approved = eligiblePlan().copy(expiresAt = Timestamp(Date(now + 60_000L)))
        assertFalse("Airplane mode must block a previously approved cached plan", allowed(approved, online = false, cached = true))
        assertFalse("Offline cache mode blocks even if connectivity reports available", allowed(approved, online = true, cached = true))
        assertFalse("Revoked cached plan stays blocked while offline", allowed(approved.copy(planStatus = PlanStatus.REVOKED.name), online = false, cached = true))
        assertFalse("Expired plan stays blocked after reconnect", allowed(approved.copy(expiresAt = Timestamp(Date(now - 1L))), online = true, cached = false))
        assertFalse("Revoked plan stays blocked after reconnect", allowed(approved.copy(planStatus = PlanStatus.REVOKED.name), online = true, cached = false))
        assertTrue("Reconnected, live, currently eligible plan may be revalidated", allowed(approved, online = true, cached = false))
        assertFalse("Missing live plan cannot fall back to a cached snapshot", ClinicalQnaEligibility.canUse(
            true, false, ServerConfirmedClinicalPlan(steps = listOf(CareStep(instruction = source.text)), isServerConfirmed = true), repo, now
        ))
    }

    @Test
    fun `cached snapshot and server read failure never authorize but server confirmation allows revalidation`() {
        val repo = VoxAiRepository()
        val now = 1_800_000_000_000L
        val plan = eligiblePlan().copy(expiresAt = Timestamp(Date(now + 60_000L)))
        assertFalse(CarePlanServerFreshness(true, true, true).isServerConfirmed)
        assertFalse(CarePlanServerFreshness(false, true, false).isServerConfirmed)
        assertFalse(CarePlanServerFreshness(true, false, false).isServerConfirmed)
        assertTrue(CarePlanServerFreshness(false, false, false).isServerConfirmed)

        fun canUse(serverConfirmed: Boolean, current: CarePlanMeta = plan) = ClinicalQnaEligibility.canUse(
            hasValidatedInternet = true,
            isUsingOfflineCache = false,
            serverPlan = ServerConfirmedClinicalPlan(
                meta = current,
                steps = listOf(CareStep(instruction = source.text)),
                isServerConfirmed = serverConfirmed
            ),
            aiRepository = repo,
            nowMillis = now
        )
        assertFalse("Failed server read is represented by no confirmation", canUse(serverConfirmed = false))
        assertTrue("Server-confirmed reconnect permits current approved evidence", canUse(serverConfirmed = true))
        assertFalse("Server-confirmed revoked plan remains ineligible", canUse(true, plan.copy(planStatus = PlanStatus.REVOKED.name)))
        assertFalse("Server-confirmed expired plan remains ineligible", canUse(true, plan.copy(expiresAt = Timestamp(Date(now - 1L)))))
    }

    @Test
    fun `ineligible offline Q and A does not invoke Gemini or local provider`() = runBlocking {
        var geminiCalls = 0
        var localCalls = 0
        val manager = VoxAiProviderManager(
            gemini = object : VoxAiProvider {
                override suspend fun generateAnswer(request: VoxAiRequest): String {
                    geminiCalls++
                    return "unexpected"
                }
            },
            local = object : VoxAiProvider {
                override suspend fun generateAnswer(request: VoxAiRequest): String {
                    localCalls++
                    return "unexpected"
                }
            }
        )
        val result = VoxAiRepository(providerManagerOverride = manager).streamGroundedResponse(
            userQuery = "How should I keep the dressing dry?",
            language = VoxLanguage.ENGLISH,
            profile = null,
            carePlanMeta = null,
            careSteps = listOf(CareStep(instruction = source.text)),
            reminders = emptyList(),
            recentJournal = emptyList(),
            recentHistory = emptyList()
        ).toList().single() as com.example.data.ai.AiResponseChunk.Complete

        assertEquals(EXACT_MISSING_PLAN_FALLBACK, result.text)
        assertEquals(0, geminiCalls)
        assertEquals(0, localCalls)
    }

    @Test
    fun `out of plan question receives fallback without exposing unrelated plan evidence`() = runBlocking {
        val repo = VoxAiRepository()
        val plan = eligiblePlan()
        val step = CareStep(id = "step1", title = "Dressing care", instruction = "Keep the dressing dry.")
        val result = repo.streamGroundedResponse(
            userQuery = "What should I eat for breakfast?",
            language = VoxLanguage.ENGLISH,
            profile = null,
            carePlanMeta = plan,
            careSteps = listOf(step),
            reminders = emptyList(),
            recentJournal = emptyList(),
            recentHistory = emptyList()
        ).toList().single() as com.example.data.ai.AiResponseChunk.Complete
        assertEquals(
            "I cannot find that information in your approved care plan. Please contact your healthcare professional for clarification.",
            result.text
        )
    }

    @Test
    fun `prompt contains only approved evidence and excludes profile journal and conversation data`() {
        val repo = VoxAiRepository()
        val prompt = repo.buildGroundedPrompt(
            userQuery = "How should I keep the dressing dry?",
            language = VoxLanguage.ENGLISH,
            profile = PatientProfile(patientName = "PHI Person", caregiverPhone = "555-0100", clinicianPhone = "555-0101"),
            carePlanMeta = eligiblePlan(),
            careSteps = listOf(CareStep(id = "step1", instruction = source.text)),
            reminders = emptyList(),
            recentJournal = listOf(JournalEntry(title = "PHI journal", notes = "Patient reported detail")),
            recentHistory = listOf(VoiceMessage(text = "PHI previous conversation"))
        )
        assertTrue(prompt.contains(source.text))
        listOf("PHI Person", "555-0100", "555-0101", "PHI journal", "Patient reported detail", "PHI previous conversation")
            .forEach { assertFalse(prompt.contains(it)) }
        assertFalse(prompt.contains("General home wound-care schedule"))
        assertFalse(prompt.contains("Fever, pus, spreading redness"))
    }

    @Test
    fun `cached missing null malformed and unknown plan statuses are unknown`() {
        listOf(
            JSONObject(),
            JSONObject().put("planStatus", JSONObject.NULL),
            JSONObject().put("planStatus", 17),
            JSONObject().put("planStatus", "future-status")
        ).forEach { json ->
            assertEquals(PlanStatus.UNKNOWN, OfflineCarePlanCache.jsonToMeta(json).statusEnum())
        }
        assertNull(OfflineCarePlanCache.jsonToMeta(JSONObject().put("expiresAtMillis", "bad" )).expiresAt)
        assertNull(OfflineCarePlanCache.jsonToMeta(JSONObject()).expiresAt)
        val restored = OfflineCarePlanCache.jsonToMeta(OfflineCarePlanCache.metaToJson(eligiblePlan()))
        assertEquals(futureExpiry, restored.expiresAt?.toDate()?.time)
    }

    @Test
    fun `approved plans without expiry or past expiry are ineligible`() {
        val repo = VoxAiRepository()
        val now = 1_800_000_000_000L
        assertFalse(repo.isEligibleClinicalPlan(eligiblePlan().copy(expiresAt = null), now))
        assertFalse(repo.isEligibleClinicalPlan(eligiblePlan().copy(expiresAt = Timestamp(Date(now))), now))
        assertFalse(repo.isEligibleClinicalPlan(eligiblePlan().copy(expiresAt = Timestamp(Date(now - 1))), now))
        assertTrue(repo.isEligibleClinicalPlan(eligiblePlan().copy(expiresAt = Timestamp(Date(now + 1))), now))
    }

    @Test
    fun `legacy messages are hidden and revalidation is patient plan and evidence bound`() {
        val history = listOf(
            VoiceMessage(role = "USER", text = "How should I keep the dressing dry?", historyOwnerUid = "patient-a"),
            VoiceMessage(role = "ASSISTANT", text = source.text, historyOwnerUid = "patient-a"),
            VoiceMessage(role = "ASSISTANT", text = EXACT_MISSING_PLAN_FALLBACK, historyOwnerUid = "patient-a")
        )
        val projected = VoiceHistorySafetyPolicy.project(history, "patient-a", true, setOf(EXACT_MISSING_PLAN_FALLBACK)) { message, question ->
            message.clinicalEvidenceId == "step:step1:en" &&
                message.clinicalPatientUid == "patient-a" &&
                question.contains("dressing")
        }
        assertEquals(VoiceHistorySafetyPolicy.UNVERIFIED_PLACEHOLDER, projected[1].text)
        assertEquals(EXACT_MISSING_PLAN_FALLBACK, projected[2].text)

        val legacyRevalidated = VoiceHistorySafetyPolicy.project(history, "patient-a", true, setOf(EXACT_MISSING_PLAN_FALLBACK)) { message, question ->
            message.text == source.text && question.contains("dressing")
        }
        assertEquals(source.text, legacyRevalidated[1].text)
        assertTrue(VoiceHistorySafetyPolicy.project(history, "patient-b", true, setOf(EXACT_MISSING_PLAN_FALLBACK)) { _, _ -> true }.isEmpty())
        val airplaneModeProjection = VoiceHistorySafetyPolicy.project(
            history, "patient-a", false, setOf(EXACT_MISSING_PLAN_FALLBACK)
        ) { _, _ -> true }
        assertEquals(VoiceHistorySafetyPolicy.UNVERIFIED_PLACEHOLDER, airplaneModeProjection[1].text)
        assertFalse("Clinical history must not be replayed while offline", VoiceHistorySafetyPolicy.maySpeak(
            isSafeNonClinicalReply = false,
            clinicalEvidenceCurrentlyEligible = false
        ))
        assertTrue("Localized contact-clinician fallback remains safe offline", VoiceHistorySafetyPolicy.maySpeak(
            isSafeNonClinicalReply = true,
            clinicalEvidenceCurrentlyEligible = false
        ))

        val repo = VoxAiRepository()
        val plan = eligiblePlan().copy(id = "current", planVersion = "v2")
        val step = CareStep(id = "step1", title = "Dressing", instruction = source.text)
        fun current(patient: String, currentPlan: CarePlanMeta?, currentStep: CareStep) =
            repo.isResponseSupportedByCurrentEvidence(
                answer = source.text,
                evidenceId = "step:step1:en",
                patientUid = patient,
                expectedPatientUid = "patient-a",
                planId = "current",
                planVersion = "v2",
                question = "How should I keep the dressing dry?",
                language = VoxLanguage.ENGLISH,
                meta = currentPlan,
                careSteps = listOf(currentStep),
                medications = emptyList(),
                nowMillis = futureExpiry - 1
            )
        assertTrue(current("patient-a", plan, step))
        assertFalse(current("patient-b", plan, step))
        assertFalse(current("patient-a", plan.copy(planStatus = PlanStatus.REVOKED.name), step))
        assertFalse(current("patient-a", plan.copy(planVersion = "v3"), step))
        assertFalse(current("patient-a", plan.copy(expiresAt = Timestamp(Date(futureExpiry - 2))), step))
        assertFalse(current("patient-a", null, step))
        assertFalse(current("patient-a", plan, step.copy(instruction = "Changed by clinician.")))
        assertTrue(repo.isLegacyResponseSupportedByCurrentEvidence(
            source.text, "How should I keep the dressing dry?", VoxLanguage.ENGLISH, plan, listOf(step), emptyList(), futureExpiry - 1
        ))
        assertFalse(repo.isLegacyResponseSupportedByCurrentEvidence(
            source.text, "How should I keep the dressing dry?", VoxLanguage.ENGLISH, plan.copy(planStatus = PlanStatus.REVOKED.name), listOf(step), emptyList(), futureExpiry - 1
        ))
    }

    @Test
    fun `irrelevant ambiguous and empty evidence return safe fallback`() = runBlocking {
        val repo = VoxAiRepository()
        suspend fun answer(question: String, steps: List<CareStep>): String =
            (repo.streamGroundedResponse(
                userQuery = question,
                language = VoxLanguage.ENGLISH,
                profile = null,
                carePlanMeta = eligiblePlan(),
                careSteps = steps,
                reminders = emptyList(),
                recentJournal = emptyList(),
                recentHistory = emptyList()
            ).toList().single() as com.example.data.ai.AiResponseChunk.Complete).text

        assertEquals(EXACT_MISSING_PLAN_FALLBACK, answer("What should I eat for breakfast?", listOf(CareStep(instruction = source.text))))
        assertEquals(EXACT_MISSING_PLAN_FALLBACK, answer("What can you do for me?", listOf(
            CareStep(instruction = "What you can do is keep the incision covered.")
        )))
        assertEquals(EXACT_MISSING_PLAN_FALLBACK, answer("How do I care for my dressing?", listOf(
            CareStep(id = "change", title = "Dressing change", instruction = "Replace the dressing."),
            CareStep(id = "check", title = "Dressing check", instruction = "Inspect the dressing.")
        )))
        assertEquals(EXACT_MISSING_PLAN_FALLBACK, answer("How do I change the dressing tonight?", listOf(
            CareStep(id = "change", title = "Night dressing change", instruction = "Replace the dressing at night."),
            CareStep(id = "check", title = "Dressing inspection", instruction = "Inspect the dressing.")
        )))
        assertEquals(EXACT_MISSING_PLAN_FALLBACK, answer("How should I change the dressing?", emptyList()))
    }

    @Test
    fun `approved Hindi Kannada and code mixed wording remains linked to its plan step`() {
        val repo = VoxAiRepository()
        val plan = eligiblePlan()
        val step = CareStep(
            id = "localized",
            title = "Dressing",
            instruction = "Keep the dressing dry.",
            instructionHi = "पट्टी सूखी रखें।",
            instructionKn = "ಪಟ್ಟಿ ಒಣವಾಗಿಡಿ."
        )
        val prompts = listOf(
            "How should I keep the dressing dry?" to VoxLanguage.ENGLISH,
            "मुझे पट्टी सूखी कैसे रखनी है?" to VoxLanguage.HINDI,
            "ಪಟ್ಟಿ ಒಣವಾಗಿಡುವುದು ಹೇಗೆ?" to VoxLanguage.KANNADA,
            "dressing dry ಹೇಗೆ?" to VoxLanguage.ENGLISH
        ).map { (question, language) ->
            repo.buildGroundedPrompt(question, language, null, plan, listOf(step), emptyList(), emptyList(), emptyList())
        }
        assertTrue(prompts[0].contains(step.instruction))
        assertTrue(prompts[1].contains(step.instructionHi))
        assertTrue(prompts[2].contains(step.instructionKn))
        assertTrue(prompts[3].contains(step.instruction))
    }
}
