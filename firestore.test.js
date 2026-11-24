const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_patient_1";
const BOB_UID = "bob_patient_2";
const DR_NAIR_UID = "dr_meera_nair_1";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any VoxCare data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("careSteps").get());
  await assertFails(unauthDb.collection("clinicians").doc(DR_NAIR_UID).get());
  await assertFails(unauthDb.collection("sharedCarePlans").doc("vxc_plan_12345678").get());
  await assertFails(unauthDb.collection("caregiverLinks").doc("vxc_cg_12345678").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      patientName: "Alice",
      preferredLanguage: "en",
      consentHealthData: true,
      consentCaregiverShare: false,
      consentLocationMaps: false,
      notificationsEnabled: true,
      onboardingDone: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Patient profile: owner create, themeMode & partial update, cross-user isolation, and ghost-field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      patientName: "Lakshmi Devi",
      ageRange: "65-74",
      procedureType: "Post-Operative Knee Dressing Care",
      preferredLanguage: "kn",
      themeMode: "DARK",
      caregiverName: "Karthik",
      caregiverPhone: "+91 98450 12345",
      caregiverRelation: "Son",
      consentHealthData: true,
      consentCaregiverShare: true,
      consentLocationMaps: false,
      notificationsEnabled: true,
      onboardingDone: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "ta",
      spokenLanguageCode: "ta",
      voiceOutputLanguageCode: "ta",
      autoDetectLanguage: true,
      autoTranslateNotes: true,
      voiceSpeed: 1.05,
      voiceEngineMode: "ON_DEVICE",
      themeMode: "LIGHT",
      conditionsJson: JSON.stringify([{ id: "c1", name: "Diabetes", active: true, clinicianVerified: false }]),
      conditionsSkipped: false,
      largeTextEnabled: true,
      highContrastEnabled: true,
      reduceAnimationsEnabled: true,
      gentleSpeechPace: true,
      privacyHideLockscreenDetails: true,
      reminderSoundEnabled: false,
      reminderVibrationEnabled: true,
      clinicianPhone: "+91 80 2222 4444",
      emergencyNumber: "112",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid themeMode
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "NEON",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject out-of-range voiceSpeed
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      voiceSpeed: 2.5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject cross-user read or write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      patientName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("VoiceNotes Phase 2 schema, speaker roles, Reminders, Medications & patient verification anti-spoof", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  // Patient Note create with diarizedSegmentsJson and audioRetainedWithConsent
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("voiceNotes").doc("note_1").set({
      noteId: "note_1",
      patientId: ALICE_UID,
      category: "PATIENT_NOTE",
      createdAtMillis: Date.now() - 5000,
      recordedAtLabel: "Nov 23, 2026 · 09:15 AM",
      speakerRole: "OTHER",
      clinicianName: "",
      originalLanguageCode: "ta",
      originalLanguageLabel: "Tamil",
      originalTranscript: "காயம் உலர்ந்திருக்கிறது.",
      translatedLanguageCode: "en",
      translatedTranscript: "The wound dressing is dry.",
      summary: "Patient reported dry wound dressing.",
      patientObservation: "Patient reported the wound dressing is dry.",
      painOrDiscomfort: "",
      careActivity: "",
      questionsOrConcerns: "",
      mentionedSymptoms: "",
      mentionedActivities: "",
      mentionedMedication: "",
      mentionedFollowUp: "",
      mentionedPrecautions: "",
      uncertainTerms: "",
      additionalNotes: "",
      userConfirmed: true,
      clinicianVerified: false,
      verifiedByClinicianUid: "",
      verifiedAtLabel: "",
      recordingReference: "",
      audioRetainedWithConsent: false,
      diarizedSegmentsJson: JSON.stringify([{ speakerLabel: "Speaker A", text: "The wound dressing is dry." }]),
      concerningFlag: false,
      sharedWithCaregiver: true,
      usedOfflineFallback: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Doctor's Advice create succeeds with clinicianVerified: false and UNKNOWN speakerRole
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("voiceNotes").doc("note_doc_1").set({
      noteId: "note_doc_1",
      patientId: ALICE_UID,
      category: "DOCTOR_ADVICE",
      createdAtMillis: Date.now() - 4000,
      recordedAtLabel: "Nov 23, 2026 · 10:30 AM",
      speakerRole: "UNKNOWN",
      clinicianName: "Dr. Meera Nair",
      originalLanguageCode: "en",
      originalLanguageLabel: "English",
      originalTranscript: "Keep the gauze dry and come back on Friday.",
      translatedLanguageCode: "en",
      translatedTranscript: "Keep the gauze dry and come back on Friday.",
      summary: "Keep gauze dry; Friday follow-up.",
      patientObservation: "Keep the gauze dry and come back on Friday.",
      painOrDiscomfort: "",
      careActivity: "Keep gauze dry",
      questionsOrConcerns: "",
      mentionedSymptoms: "",
      mentionedActivities: "Keep gauze dry",
      mentionedMedication: "paracetamol",
      mentionedFollowUp: "Friday",
      mentionedPrecautions: "Keep gauze dry",
      uncertainTerms: "",
      additionalNotes: "",
      userConfirmed: true,
      clinicianVerified: false,
      verifiedByClinicianUid: "",
      verifiedAtLabel: "",
      recordingReference: "",
      audioRetainedWithConsent: false,
      diarizedSegmentsJson: "[]",
      concerningFlag: false,
      sharedWithCaregiver: false,
      usedOfflineFallback: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Patient spoofing clinicianVerified: true MUST fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("voiceNotes").doc("note_doc_1").update({
      clinicianVerified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Patient cannot spoof CLINICIAN_VERIFIED medication instruction
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("medications").doc("med_spoof").set({
      medicationName: "Paracetamol",
      clinicianApprovedDosage: "500mg",
      clinicianApprovedFrequency: "Twice daily",
      prescribingClinician: "Dr. Meera Nair",
      prescribingClinicianUid: ALICE_UID,
      verificationStatus: "CLINICIAN_VERIFIED",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Patient can record UNVERIFIED_MENTION medication mention from a voice note
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("medications").doc("med_mention_1").set({
      medicationName: "Paracetamol",
      verificationStatus: "UNVERIFIED_MENTION",
      sourceNoteOrPrescriptionRef: "Voice note note_doc_1",
      patientUnderstood: false,
      revoked: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reminder create/update with timingSlot and scheduledDateIso
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_1").set({
      title: "Evening Dressing Change",
      description: "Step 2",
      reminderType: "CARE_STEP",
      hourOfDay: 18,
      minute: 0,
      dateLabel: "Daily · 06:00 PM",
      scheduledDateIso: "2026-11-24",
      timingSlot: "Evening",
      medicationId: "",
      enabled: true,
      completed: false,
      completedAtLabel: "",
      missedAcknowledged: false,
      calendarSyncReady: true,
      calendarSyncStatus: "LOCAL_SCHEDULED",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("voiceNotes").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("medications").get());
});

test("Real clinician workflow: profile, consent invite, claim link, permitted note/plan/Rx actions, and instant revocation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const drDb = testEnv.authenticatedContext(DR_NAIR_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  const futureDate = new Date(Date.now() + 7 * 24 * 3600000);

  // 1. Clinician registers profile
  await assertSucceeds(
    drDb.collection("clinicians").doc(DR_NAIR_UID).set({
      uid: DR_NAIR_UID,
      fullName: "Dr. Meera Nair",
      credentials: "MS (General Surgery)",
      specialty: "Surgical Wound Care",
      clinicName: "St. Martha's Surgical Recovery Clinic",
      licenseNumber: "KMC-88412",
      phone: "+91 80 2222 4444",
      verifiedClinician: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Unlinked clinician CANNOT read Alice's notes yet
  await assertFails(drDb.collection("users").doc(ALICE_UID).collection("voiceNotes").get());

  // 2. Alice creates a consent-scoped clinician invite
  const inviteCode = "vxc_cli_test1234";
  await assertSucceeds(
    aliceDb.collection("clinicianInvites").doc(inviteCode).set({
      patientUid: ALICE_UID,
      patientDisplayName: "Lakshmi Devi",
      allowViewNotes: true,
      allowViewObservations: true,
      allowManageCarePlan: true,
      allowPrescribeMeds: true,
      expiresAtMillis: futureDate.getTime(),
      revoked: false,
      expiresAt: futureDate,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 3. Dr. Nair claims the invite into deterministic clinicianPatientLinks/{patientUid}_{clinicianUid}
  const linkDocId = `${ALICE_UID}_${DR_NAIR_UID}`;
  await assertSucceeds(
    drDb.collection("clinicianPatientLinks").doc(linkDocId).set({
      inviteCode,
      patientUid: ALICE_UID,
      patientDisplayName: "Lakshmi Devi",
      clinicianUid: DR_NAIR_UID,
      clinicianName: "Dr. Meera Nair",
      clinicianCredentials: "MS (General Surgery)",
      clinicName: "St. Martha's Surgical Recovery Clinic",
      clinicianLicenseNumber: "KMC-88412",
      allowViewNotes: true,
      allowViewObservations: true,
      allowManageCarePlan: true,
      allowPrescribeMeds: true,
      revoked: false,
      expiresAtMillis: futureDate.getTime(),
      acceptedAtLabel: "Nov 24, 2026",
      expiresAt: futureDate,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice creates a patient-recorded Doctor's Advice note
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("voiceNotes").doc("doc_advice_1").set({
      noteId: "doc_advice_1",
      patientId: ALICE_UID,
      category: "DOCTOR_ADVICE",
      createdAtMillis: Date.now() - 3000,
      recordedAtLabel: "Nov 24, 2026 · 09:00 AM",
      speakerRole: "DOCTOR",
      clinicianName: "Dr. Meera Nair",
      originalLanguageCode: "en",
      originalLanguageLabel: "English",
      originalTranscript: "Use sterile saline and keep dressing dry.",
      translatedLanguageCode: "en",
      translatedTranscript: "Use sterile saline and keep dressing dry.",
      summary: "Use sterile saline and keep dry.",
      patientObservation: "Use sterile saline and keep dressing dry.",
      painOrDiscomfort: "",
      careActivity: "Saline clean",
      questionsOrConcerns: "",
      additionalNotes: "",
      userConfirmed: true,
      clinicianVerified: false,
      verifiedByClinicianUid: "",
      verifiedAtLabel: "",
      audioRetainedWithConsent: false,
      diarizedSegmentsJson: "[]",
      concerningFlag: false,
      sharedWithCaregiver: false,
      usedOfflineFallback: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 4. Linked Dr. Nair reads Alice's notes and marks Doctor's Advice clinicianVerified: true
  await assertSucceeds(drDb.collection("users").doc(ALICE_UID).collection("voiceNotes").get());
  await assertSucceeds(
    drDb.collection("users").doc(ALICE_UID).collection("voiceNotes").doc("doc_advice_1").update({
      clinicianVerified: true,
      verifiedByClinicianUid: DR_NAIR_UID,
      verifiedAtLabel: "Nov 24, 2026 · 09:30 AM",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Clinician approves versioned care plan & prescribes verified medication
  await assertSucceeds(
    drDb.collection("users").doc(ALICE_UID).collection("carePlanVersions").doc("ver_2_0").set({
      planTitle: "Knee Incision Recovery",
      planVersion: "v2.0",
      clinicianName: "Dr. Meera Nair",
      clinicName: "St. Martha's Surgical Recovery Clinic",
      clinicianUid: DR_NAIR_UID,
      clinicianVerified: true,
      planStatus: "APPROVED",
      aboutPlan: "Updated post-op protocol",
      warningSigns: "Fever or pus",
      nextAppointmentTitle: "Suture Removal",
      nextAppointmentDateTime: "Nov 28, 2026 · 11:00 AM",
      stepsJson: "[]",
      summaryNote: "Approved by Dr. Nair",
      createdAtLabel: "Nov 24, 2026",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    drDb.collection("users").doc(ALICE_UID).collection("medications").doc("med_rx_1").set({
      medicationName: "Paracetamol 500mg",
      clinicianApprovedDosage: "500mg",
      clinicianApprovedFrequency: "Twice daily after food",
      timingSlots: ["Morning 08:00", "Evening 08:00"],
      startDate: "Nov 24, 2026",
      endDate: "Nov 29, 2026",
      prescribingClinician: "Dr. Meera Nair",
      prescribingClinicianUid: DR_NAIR_UID,
      clinicianLicenseNumber: "KMC-88412",
      verificationStatus: "CLINICIAN_VERIFIED",
      sourceNoteOrPrescriptionRef: "Discharge Rx #402",
      notes: "Do not exceed 4 tablets in 24 hours",
      patientUnderstood: false,
      revoked: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Patient can confirm understanding of verified Rx without changing verificationStatus or dosage
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("medications").doc("med_rx_1").update({
      patientUnderstood: true,
      patientUnderstoodAtLabel: "Nov 24, 2026 · 10:00 AM",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob (unrelated) still has zero access
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("medications").get());

  // 5. Alice revokes clinician link -> Dr. Nair loses read/write access immediately
  await assertSucceeds(
    aliceDb.collection("clinicianPatientLinks").doc(linkDocId).update({
      revoked: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(drDb.collection("users").doc(ALICE_UID).collection("voiceNotes").get());
  await assertFails(drDb.collection("users").doc(ALICE_UID).collection("medications").get());
});

test("Phase 8B security: patient anti-spoof on carePlanMeta/Versions, caregiver isolation & revocation, and scoped clinician permissions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const drDb = testEnv.authenticatedContext(DR_NAIR_UID).firestore();
  const caregiverDb = testEnv.authenticatedContext("caregiver_son_1").firestore();
  const ts = new Date(Date.now() - 5000);
  const futureDate = new Date(Date.now() + 7 * 24 * 3600000);

  // 1. Patient cannot self-verify carePlanMeta or carePlanVersions
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("carePlanMeta").doc("current").set({
      planTitle: "Knee Plan",
      planVersion: "v1.0",
      clinicianName: "Dr. Meera Nair",
      clinicName: "Clinic",
      sourceLabel: "Patient",
      lastUpdatedLabel: "Nov 24, 2026",
      nextAppointmentTitle: "Review",
      nextAppointmentDateTime: "Nov 28, 2026",
      sampleData: false,
      clinicianVerified: true,
      verifiedByClinicianUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("carePlanVersions").doc("spoof_ver").set({
      planTitle: "Knee Plan",
      planVersion: "v2.0",
      clinicianName: "Dr. Meera Nair",
      clinicName: "Clinic",
      clinicianUid: ALICE_UID,
      clinicianVerified: true,
      planStatus: "APPROVED",
      stepsJson: "[]",
      createdAtLabel: "Nov 24, 2026",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 2. Caregiver link grants scoped snapshot read ONLY while unrevoked, never direct medical subcollections
  const cgLinkId = "vxc_cg_test9999";
  await assertSucceeds(
    aliceDb.collection("caregiverLinks").doc(cgLinkId).set({
      ownerUid: ALICE_UID,
      patientDisplayName: "Lakshmi Devi",
      caregiverName: "Karthik",
      caregiverPhone: "+91 98450 12345",
      caregiverRelation: "Son",
      allowViewCarePlan: true,
      allowViewConsentedJournal: true,
      revoked: false,
      expiresAtMillis: futureDate.getTime(),
      carePlanSummaryJson: "{\"planTitle\":\"Knee Care\"}",
      consentedJournalJson: "[]",
      expiresAt: futureDate,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(caregiverDb.collection("caregiverLinks").doc(cgLinkId).get());
  await assertFails(caregiverDb.collection("users").doc(ALICE_UID).collection("medications").get());
  await assertFails(caregiverDb.collection("users").doc(ALICE_UID).collection("voiceNotes").get());
  await assertFails(caregiverDb.collection("users").doc(ALICE_UID).collection("journalEntries").get());

  // Caregiver revocation takes effect immediately
  await assertSucceeds(
    aliceDb.collection("caregiverLinks").doc(cgLinkId).update({
      revoked: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(caregiverDb.collection("caregiverLinks").doc(cgLinkId).get());

  // 3. Narrow clinician scope: allowViewNotes=true ONLY -> blocks observations, carePlan writes, and Rx writes
  await assertSucceeds(
    drDb.collection("clinicians").doc(DR_NAIR_UID).set({
      uid: DR_NAIR_UID,
      fullName: "Dr. Meera Nair",
      credentials: "MS",
      specialty: "Surgery",
      clinicName: "St. Martha's Clinic",
      licenseNumber: "KMC-88412",
      verifiedClinician: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  const scopedInvite = "vxc_cli_notesonly1";
  await assertSucceeds(
    aliceDb.collection("clinicianInvites").doc(scopedInvite).set({
      patientUid: ALICE_UID,
      patientDisplayName: "Lakshmi Devi",
      allowViewNotes: true,
      allowViewObservations: false,
      allowManageCarePlan: false,
      allowPrescribeMeds: false,
      expiresAtMillis: futureDate.getTime(),
      revoked: false,
      expiresAt: futureDate,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  const linkDocId = `${ALICE_UID}_${DR_NAIR_UID}`;
  await assertSucceeds(
    drDb.collection("clinicianPatientLinks").doc(linkDocId).set({
      inviteCode: scopedInvite,
      patientUid: ALICE_UID,
      patientDisplayName: "Lakshmi Devi",
      clinicianUid: DR_NAIR_UID,
      clinicianName: "Dr. Meera Nair",
      clinicName: "St. Martha's Clinic",
      clinicianLicenseNumber: "KMC-88412",
      allowViewNotes: true,
      allowViewObservations: false,
      allowManageCarePlan: false,
      allowPrescribeMeds: false,
      revoked: false,
      expiresAtMillis: futureDate.getTime(),
      expiresAt: futureDate,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(drDb.collection("users").doc(ALICE_UID).collection("voiceNotes").get());
  await assertFails(drDb.collection("users").doc(ALICE_UID).collection("journalEntries").get());
  await assertFails(
    drDb.collection("users").doc(ALICE_UID).collection("medications").doc("med_unauth").set({
      medicationName: "Paracetamol",
      prescribingClinicianUid: DR_NAIR_UID,
      verificationStatus: "CLINICIAN_VERIFIED",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    drDb.collection("users").doc(ALICE_UID).collection("carePlanVersions").doc("ver_unauth").set({
      planTitle: "Unauthorized Plan",
      planVersion: "v9.9",
      clinicianName: "Dr. Meera Nair",
      clinicName: "St. Martha's Clinic",
      clinicianUid: DR_NAIR_UID,
      clinicianVerified: true,
      planStatus: "APPROVED",
      stepsJson: "[]",
      createdAtLabel: "Nov 24, 2026",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});
