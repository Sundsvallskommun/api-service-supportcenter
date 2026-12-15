package se.sundsvall.supportcenter.service.mapper;

import generated.client.pob.PobMemo;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import se.sundsvall.supportcenter.api.model.Note;
import se.sundsvall.supportcenter.api.model.UpdateCaseRequest;
import se.sundsvall.supportcenter.api.model.enums.NoteType;

import static java.time.LocalDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.format.DateTimeFormatter.ofPattern;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.CUSTOM_STATUS_MAP;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.DEFAULT_TYPE;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_ACTION_ID;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_CASE_CATEGORY;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_CASE_STATUS;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_CLOSURE_CODE;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_EXTERNAL_CASE_ID;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_ID;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_ITEM_NAME;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_RESPONSIBLE;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_RESPONSIBLE_GROUP;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_SHOP_CI_NAME;

class UpdateCaseMapperTest {

	@Test
	void toPobPayload() {

		// Parameter values.
		final var caseId = "caseId";
		final var caseCategory = "caseCategory";
		final var caseStatus = "Opened";
		final var closureCode = "closureCode";
		final var externalCaseId = "externalCaseId";
		final var hardwareName = "hardwareName";
		final var noteText = "noteText";
		final var noteType = NoteType.PROBLEM;
		final var responsibleGroup = "responsibleGroup";

		final var updateCaseRequest = UpdateCaseRequest.create()
			.withCaseCategory(caseCategory)
			.withCaseStatus(caseStatus)
			.withClosureCode(closureCode)
			.withExternalCaseId(externalCaseId)
			.withHardwareName(hardwareName)
			.withNote(Note.create()
				.withText(noteText)
				.withType(noteType))
			.withResponsibleGroup(responsibleGroup);

		// Call
		final var resultList = UpdateCaseMapper.toPobPayloads(caseId, updateCaseRequest);

		// Verification
		assertThat(resultList).hasSize(1);
		final var result = resultList.stream().findFirst().get();

		assertThat(result).isNotNull();
		assertThat(result.getLinks()).isNotNull().isEmpty();
		assertThat(result.getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(result.getData()).isNotNull()
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_CASE_CATEGORY, caseCategory)
			.containsEntry(KEY_CASE_STATUS, caseStatus)
			.containsEntry(KEY_CLOSURE_CODE, closureCode)
			.containsEntry(KEY_EXTERNAL_CASE_ID, externalCaseId)
			.containsEntry(KEY_SHOP_CI_NAME, hardwareName)
			.containsEntry(KEY_RESPONSIBLE_GROUP, responsibleGroup)
			.containsEntry(KEY_RESPONSIBLE, null)
			.doesNotContainKey(KEY_ACTION_ID);

		// Two different notes.
		assertThat(result.getMemo()).isNotNull().hasSize(2);
		assertThat(result.getMemo().get(NoteType.PROBLEM.toValue())).isNotNull();
		assertThat(result.getMemo().get(NoteType.PROBLEM.toValue()).getMemo()).isEqualTo(noteText);
		assertThat(result.getMemo().get(NoteType.PROBLEM.toValue()).getExtension()).isEqualTo(".html");
		assertThat(result.getMemo().get(NoteType.PROBLEM.toValue()).getHandleSeparators()).isTrue();
		assertThat(result.getMemo().get(NoteType.PROBLEM.toValue()).getIsValidForWeb()).isFalse();
		assertThat(result.getMemo().get(NoteType.PROBLEM.toValue()).getStyle()).isEqualTo(PobMemo.StyleEnum.NUMBER_2);
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue())).isNotNull();
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getMemo()).isEqualTo("Status: 'Opened'");
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getExtension()).isEqualTo(".html");
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getHandleSeparators()).isTrue();
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getIsValidForWeb()).isFalse();
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getStyle()).isEqualTo(PobMemo.StyleEnum.NUMBER_2);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '"', value = {
		"Delivered            | Beställning levererad. Stöldmärkning: 'hardwareName'",
		"DeliveredAccessories | Beställningen är skickad. Stöldmärkning: 'hardwareName'"
	})
	void toPobPayloadsWhenStatusIsDelivered(final String caseStatus, final String expectedStatusNote) {

		// Parameter values.
		final var caseId = "caseId";
		final var caseCategory = "caseCategory";
		final var closureCode = "closureCode";
		final var externalCaseId = "externalCaseId";
		final var hardwareName = "hardwareName";
		final var noteText = "noteText";
		final var noteType = NoteType.PROBLEM;
		final var responsibleGroup = "responsibleGroup";

		final var updateCaseRequest = UpdateCaseRequest.create()
			.withCaseCategory(caseCategory)
			.withCaseStatus(caseStatus)
			.withClosureCode(closureCode)
			.withExternalCaseId(externalCaseId)
			.withHardwareName(hardwareName)
			.withNote(Note.create()
				.withText(noteText)
				.withType(noteType))
			.withResponsibleGroup(responsibleGroup);

		// Call
		final var resultList = UpdateCaseMapper.toPobPayloads(caseId, updateCaseRequest);

		// Verification
		assertThat(resultList).hasSize(2);
		final var firstResult = resultList.getFirst();
		final var secondResult = resultList.getLast();

		// Assert first call.
		assertThat(firstResult.getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(firstResult.getData()).isNotNull()
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_CASE_CATEGORY, caseCategory)
			.containsEntry(KEY_CASE_STATUS, CUSTOM_STATUS_MAP.get(caseStatus).getFirst().getAttributes().get(KEY_CASE_STATUS))
			.containsEntry(KEY_CLOSURE_CODE, CUSTOM_STATUS_MAP.get(caseStatus).getFirst().getAttributes().get(KEY_CLOSURE_CODE)) // First call contain closure code.
			.containsEntry(KEY_EXTERNAL_CASE_ID, externalCaseId)
			.containsEntry(KEY_RESPONSIBLE_GROUP, responsibleGroup)
			.containsEntry(KEY_RESPONSIBLE, null)
			.doesNotContainKey(KEY_ACTION_ID);

		// Two different notes.
		assertThat(firstResult.getMemo()).isNotNull().hasSize(2);
		assertThat(firstResult.getMemo()).isNotNull();
		assertThat(firstResult.getMemo().get(NoteType.PROBLEM.toValue())).isNotNull();
		assertThat(firstResult.getMemo().get(NoteType.PROBLEM.toValue()).getMemo()).isEqualTo(noteText);
		assertThat(firstResult.getMemo().get(NoteType.PROBLEM.toValue()).getExtension()).isEqualTo(".html");
		assertThat(firstResult.getMemo().get(NoteType.PROBLEM.toValue()).getHandleSeparators()).isTrue();
		assertThat(firstResult.getMemo().get(NoteType.PROBLEM.toValue()).getIsValidForWeb()).isFalse();
		assertThat(firstResult.getMemo().get(NoteType.PROBLEM.toValue()).getStyle()).isEqualTo(PobMemo.StyleEnum.NUMBER_2);
		assertThat(firstResult.getMemo().get(CUSTOM_STATUS_MAP.get(caseStatus).getFirst().getStatusNoteType().toValue()).getMemo()).isEqualTo(expectedStatusNote);
		assertThat(firstResult.getMemo().get(CUSTOM_STATUS_MAP.get(caseStatus).getFirst().getStatusNoteType().toValue()).getExtension()).isEqualTo(".html");
		assertThat(firstResult.getMemo().get(CUSTOM_STATUS_MAP.get(caseStatus).getFirst().getStatusNoteType().toValue()).getHandleSeparators()).isTrue();
		assertThat(firstResult.getMemo().get(CUSTOM_STATUS_MAP.get(caseStatus).getFirst().getStatusNoteType().toValue()).getIsValidForWeb()).isFalse();
		assertThat(firstResult.getMemo().get(CUSTOM_STATUS_MAP.get(caseStatus).getFirst().getStatusNoteType().toValue()).getStyle()).isEqualTo(PobMemo.StyleEnum.NUMBER_2);

		// Assert second call.
		assertThat(secondResult.getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(secondResult.getData()).isNotNull()
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_CASE_CATEGORY, caseCategory)
			.containsEntry(KEY_CASE_STATUS, CUSTOM_STATUS_MAP.get(caseStatus).get(1).getAttributes().get(KEY_CASE_STATUS))
			.containsEntry(KEY_CLOSURE_CODE, closureCode) // Contains the original closure code (not overwritten)
			.containsEntry(KEY_EXTERNAL_CASE_ID, externalCaseId)
			.containsEntry(KEY_RESPONSIBLE_GROUP, responsibleGroup)
			.containsEntry(KEY_RESPONSIBLE, null)
			.doesNotContainKey(KEY_ACTION_ID);
	}

	@Test
	void toPobPayloadWhenNoteIsNull() {

		// Parameter values.
		final var caseId = "caseId";
		final var caseCategory = "caseCategory";
		final var closureCode = "closureCode";
		final var externalCaseId = "externalCaseId";
		final var hardwareName = "hardwareName";
		final var responsibleGroup = "responsibleGroup";

		final var updateCaseRequest = UpdateCaseRequest.create()
			.withCaseCategory(caseCategory)
			.withClosureCode(closureCode)
			.withExternalCaseId(externalCaseId)
			.withHardwareName(hardwareName)
			.withResponsibleGroup(responsibleGroup);

		// Call
		final var resultList = UpdateCaseMapper.toPobPayloads(caseId, updateCaseRequest);

		// Verification
		assertThat(resultList).hasSize(1);
		final var result = resultList.stream().findFirst().get();

		assertThat(result).isNotNull();
		assertThat(result.getLinks()).isNotNull().isEmpty();
		assertThat(result.getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(result.getData()).isNotNull()
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_CASE_CATEGORY, caseCategory)
			.containsEntry(KEY_CLOSURE_CODE, closureCode)
			.containsEntry(KEY_EXTERNAL_CASE_ID, externalCaseId)
			.containsEntry(KEY_SHOP_CI_NAME, hardwareName)
			.containsEntry(KEY_RESPONSIBLE_GROUP, responsibleGroup)
			.containsEntry(KEY_RESPONSIBLE, null);
		assertThat(result.getMemo()).isNull();
	}

	@Test
	void toPobPayloadWhenNoteIsNullAndStatusProvided() {

		// Parameter values.
		final var caseId = "caseId";
		final var caseCategory = "caseCategory";
		final var caseStatus = "Opened";
		final var closureCode = "closureCode";
		final var externalCaseId = "externalCaseId";
		final var hardwareName = "hardwareName";
		final var responsibleGroup = "responsibleGroup";

		final var updateCaseRequest = UpdateCaseRequest.create()
			.withCaseCategory(caseCategory)
			.withCaseStatus(caseStatus)
			.withClosureCode(closureCode)
			.withExternalCaseId(externalCaseId)
			.withHardwareName(hardwareName)
			.withResponsibleGroup(responsibleGroup);

		// Call
		final var resultList = UpdateCaseMapper.toPobPayloads(caseId, updateCaseRequest);

		// Verification
		assertThat(resultList).hasSize(1);
		final var result = resultList.stream().findFirst().get();

		assertThat(result).isNotNull();
		assertThat(result.getLinks()).isNotNull().isEmpty();
		assertThat(result.getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(result.getData()).isNotNull()
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_CASE_CATEGORY, caseCategory)
			.containsEntry(KEY_CASE_STATUS, caseStatus)
			.containsEntry(KEY_CLOSURE_CODE, closureCode)
			.containsEntry(KEY_EXTERNAL_CASE_ID, externalCaseId)
			.containsEntry(KEY_SHOP_CI_NAME, hardwareName)
			.containsEntry(KEY_RESPONSIBLE_GROUP, responsibleGroup)
			.containsEntry(KEY_RESPONSIBLE, null);
		assertThat(result.getMemo()).isNotNull();
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue())).isNotNull();
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getMemo()).isEqualTo("Status: 'Opened'");
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getExtension()).isEqualTo(".html");
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getHandleSeparators()).isTrue();
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getIsValidForWeb()).isFalse();
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getStyle()).isEqualTo(PobMemo.StyleEnum.NUMBER_2);
	}

	@Test
	void toPobPayloadWhenNoteIsProvidedWithSameTypeAsTheStatusNote() {

		// Parameter values.
		final var caseId = "caseId";
		final var caseStatus = "Opened";
		final var noteText = "noteText";
		final var noteType = NoteType.WORKNOTE;

		final var updateCaseRequest = UpdateCaseRequest.create()
			.withCaseStatus(caseStatus)
			.withNote(Note.create()
				.withText(noteText)
				.withType(noteType));

		// Call
		final var resultList = UpdateCaseMapper.toPobPayloads(caseId, updateCaseRequest);

		// Verification
		assertThat(resultList).hasSize(1);
		final var result = resultList.stream().findFirst().get();

		assertThat(result).isNotNull();
		assertThat(result.getLinks()).isNotNull().isEmpty();
		assertThat(result.getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(result.getData()).isNotNull()
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_CASE_STATUS, caseStatus);
		assertThat(result.getMemo()).isNotNull().hasSize(1);
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue())).isNotNull();
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getMemo()).isEqualTo(noteText + " | Status: 'Opened'"); // Status note is appended to existing note.
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getExtension()).isEqualTo(".html");
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getHandleSeparators()).isTrue();
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getIsValidForWeb()).isFalse();
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getStyle()).isEqualTo(PobMemo.StyleEnum.NUMBER_2);
	}

	@Test
	void toPobPayloadResponsibleIsNotSetWhenNotNeeded() {

		// Parameter values.
		final var caseId = "caseId";

		final var updateCaseRequest = UpdateCaseRequest.create();

		// Call
		final var resultList = UpdateCaseMapper.toPobPayloads(caseId, updateCaseRequest);

		// Verification
		assertThat(resultList).hasSize(1);
		final var result = resultList.stream().findFirst().get();

		assertThat(result).isNotNull();
		assertThat(result.getLinks()).isNotNull().isEmpty();
		assertThat(result.getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(result.getData()).isNotNull()
			.doesNotContainKey(KEY_RESPONSIBLE_GROUP)
			.doesNotContainKey(KEY_RESPONSIBLE);
		assertThat(result.getMemo()).isNull();
	}

	@Test
	void toPobPayloadWithImeiNumberAndModelName() {

		// Parameter values.
		final var caseId = "caseId";
		final var imeiNumber = "imeiNumber";
		final var modelName = "modelName";

		final var updateCaseRequest = UpdateCaseRequest.create()
			.withImeiNumber(imeiNumber)
			.withModelName(modelName);

		// Call
		final var resultList = UpdateCaseMapper.toPobPayloads(caseId, updateCaseRequest);

		// Verification
		assertThat(resultList).hasSize(1);
		final var result = resultList.stream().findFirst().get();

		assertThat(result).isNotNull();
		assertThat(result.getLinks()).isNotNull().isEmpty();
		assertThat(result.getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(result.getData()).isNotNull()
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_SHOP_CI_NAME, imeiNumber)
			.containsEntry(KEY_ITEM_NAME, modelName);
		assertThat(result.getMemo()).isNull();
	}

	@Test
	void toPobPayloadsWhenStatusIsDeliveredWithImeiNumber() {

		// Parameter values.
		final var caseId = "caseId";
		final var caseStatus = "Delivered";
		final var imeiNumber = "imeiNumber";

		final var updateCaseRequest = UpdateCaseRequest.create()
			.withCaseStatus(caseStatus)
			.withImeiNumber(imeiNumber);

		// Call
		final var resultList = UpdateCaseMapper.toPobPayloads(caseId, updateCaseRequest);

		// Verification
		assertThat(resultList).hasSize(2);
		final var firstResult = resultList.getFirst();
		final var secondResult = resultList.getLast();

		assertThat(firstResult.getData()).containsEntry(KEY_SHOP_CI_NAME, imeiNumber);
		assertThat(firstResult.getMemo().get(NoteType.SOLUTION.toValue()).getMemo()).isEqualTo("Beställning levererad. Stöldmärkning: 'imeiNumber'");
		assertThat(secondResult.getData()).containsEntry(KEY_CASE_STATUS, CUSTOM_STATUS_MAP.get(caseStatus).get(1).getAttributes().get(KEY_CASE_STATUS));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"Delivered            | Beställning levererad",
		"DeliveredAccessories | Beställningen är skickad"
	})
	void toPobPayloadsWhenStatusIsDeliveredWithoutHardwareNameAndImeiNumber(final String caseStatus, final String expectedStatusNote) {

		// Parameter values.
		final var caseId = "caseId";

		final var updateCaseRequest = UpdateCaseRequest.create()
			.withCaseStatus(caseStatus);

		// Call
		final var resultList = UpdateCaseMapper.toPobPayloads(caseId, updateCaseRequest);

		// Verification
		assertThat(resultList).hasSize(2);
		final var firstResult = resultList.getFirst();
		final var secondResult = resultList.getLast();

		assertThat(firstResult.getData()).doesNotContainKey(KEY_SHOP_CI_NAME);
		assertThat(firstResult.getMemo().get(NoteType.SOLUTION.toValue()).getMemo()).isEqualTo(expectedStatusNote);
		assertThat(secondResult.getData()).containsEntry(KEY_CASE_STATUS, CUSTOM_STATUS_MAP.get(caseStatus).get(1).getAttributes().get(KEY_CASE_STATUS));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '"', nullValues = "null", value = {
		"null   | null    | null | Beställningen är skickad",
		"\" \"    | null    | null | Beställningen är skickad",
		"ABC123 | null    | null | Beställningen är skickad. ABC123 är skickad",
		"null   | WB12345 | null | Beställningen är skickad. Stöldmärkning: 'WB12345'",
		"ABC123 | WB12345 | null | Beställningen är skickad. ABC123 är skickad. Stöldmärkning: 'WB12345'",
		"ABC123 | null    | 7025 | Beställningen är skickad. ABC123 är skickad. Stöldmärkning: '7025'"
	})
	void toPobPayloadsWhenStatusIsDeliveredAccessories(final String serialNumber, final String hardwareName, final String imeiNumber, final String expectedSolution) {
		final var updateCaseRequest = UpdateCaseRequest.create()
			.withCaseStatus("DeliveredAccessories")
			.withSerialNumber(serialNumber)
			.withHardwareName(hardwareName)
			.withImeiNumber(imeiNumber);

		final var result = UpdateCaseMapper.toPobPayloads("caseId", updateCaseRequest).getFirst();

		assertThat(result.getMemo().get(NoteType.SOLUTION.toValue()).getMemo()).isEqualTo(expectedSolution);
	}

	@Test
	void toPobPayloadsWhenStatusIsDeliveredAccessoriesAndSupplierSentSolution() {
		final var updateCaseRequest = UpdateCaseRequest.create()
			.withCaseStatus("DeliveredAccessories")
			.withSerialNumber("ABC123")
			.withNote(Note.create().withType(NoteType.SOLUTION).withText("noteText"));

		final var result = UpdateCaseMapper.toPobPayloads("caseId", updateCaseRequest).getFirst();

		assertThat(result.getMemo().get(NoteType.SOLUTION.toValue()).getMemo()).isEqualTo("noteText | Beställningen är skickad. ABC123 är skickad");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '"', nullValues = "null", value = {
		"Delivered   | Solution                | null    | Beställning levererad",
		"Delivered   | Solution                | WB12345 | Beställning levererad. Stöldmärkning: 'WB12345'",
		"DeliveredIT | CaseInternalNotesCustom | null    | Beställning levererad",
		"DeliveredIT | CaseInternalNotesCustom | WB12345 | Beställning levererad. Stöldmärkning: 'WB12345'"
	})
	void toPobPayloadsDoesNotAddSerialNumberToNoteForComputers(final String caseStatus, final String memoKey, final String hardwareName, final String expectedStatusNote) {
		final var updateCaseRequest = UpdateCaseRequest.create()
			.withCaseStatus(caseStatus)
			.withSerialNumber("ABC123")
			.withHardwareName(hardwareName);

		final var result = UpdateCaseMapper.toPobPayloads("caseId", updateCaseRequest).getFirst();

		assertThat(result.getMemo().get(memoKey).getMemo()).isEqualTo(expectedStatusNote);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '"', nullValues = "null", value = {
		"hardwareName | Beställning levererad. Stöldmärkning: 'hardwareName'",
		"null         | Beställning levererad"
	})
	void toPobPayloadsWhenStatusIsDeliveredIT(final String hardwareName, final String expectedStatusNote) {

		// Parameter values.
		final var caseId = "caseId";
		final var noteText = "noteText";

		final var updateCaseRequest = UpdateCaseRequest.create()
			.withCaseStatus("DeliveredIT")
			.withHardwareName(hardwareName)
			.withNote(Note.create()
				.withText(noteText)
				.withType(NoteType.WORKNOTE));

		// Call
		final var before = now(systemDefault()).truncatedTo(MILLIS);
		final var resultList = UpdateCaseMapper.toPobPayloads(caseId, updateCaseRequest);
		final var after = now(systemDefault());

		// Verification. The case stays open, so there is one call, no closure code and the status note is a worknote.
		assertThat(resultList).hasSize(1);
		final var result = resultList.getFirst();
		assertThat(result.getData())
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_CASE_STATUS, "In Process")
			.doesNotContainKey(KEY_CLOSURE_CODE);
		assertThat(result.getMemo()).containsOnlyKeys(NoteType.WORKNOTE.toValue());
		assertThat(result.getMemo().get(NoteType.WORKNOTE.toValue()).getMemo()).isEqualTo(noteText + " | " + expectedStatusNote);

		// The action id is the status and the time of the call, which is what makes POB see it as a new action.
		final var actionId = (String) result.getData().get(KEY_ACTION_ID);
		assertThat(actionId).matches("DeliveredIT;\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d{3}");
		assertThat(LocalDateTime.parse(actionId.substring("DeliveredIT;".length()), ofPattern("yyyy-MM-dd HH:mm:ss.SSS"))).isBetween(before, after);
	}
}
