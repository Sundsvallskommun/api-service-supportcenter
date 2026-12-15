package se.sundsvall.supportcenter.service;

import generated.client.pob.PobPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.supportcenter.api.model.Note;
import se.sundsvall.supportcenter.api.model.UpdateCaseRequest;
import se.sundsvall.supportcenter.api.model.enums.NoteType;
import se.sundsvall.supportcenter.integration.pob.POBIntegration;
import se.sundsvall.supportcenter.service.processor.ProcessorInterface;
import se.sundsvall.supportcenter.service.processor.SerialNumberProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.CUSTOM_STATUS_MAP;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.DEFAULT_TYPE;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_CASE_CATEGORY;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_CASE_STATUS;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_CI_INFO;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_CI_INFO2;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_CLOSURE_CODE;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_EXTERNAL_CASE_ID;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_ID;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_RESPONSIBLE;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_RESPONSIBLE_GROUP;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.STATUS_CLOSED;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.STATUS_SOLVED;

@ExtendWith(MockitoExtension.class)
class UpdateCaseServiceTest {

	@Mock
	private POBIntegration pobIntegrationMock;

	@Mock
	private ConfigurationService configurationServiceMock;

	@Mock
	private TrueProcessor trueProcessorMock;

	@Mock
	private FalseProcessor falseProcessorMock;

	@Spy
	private final List<ProcessorInterface> processorListSpy = new ArrayList<>();

	@InjectMocks
	private CaseService caseService;

	@Captor
	private ArgumentCaptor<PobPayload> pobPayloadCaptor;

	@BeforeEach
	void setup() {
		processorListSpy.clear();
		processorListSpy.add(trueProcessorMock);
		processorListSpy.add(falseProcessorMock);
	}

	@Test
	void updateCase() {
		when(trueProcessorMock.shouldProcess(any())).thenReturn(true);

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var externalCaseId = "External-12345";
		final var noteText = "A minor note";
		final var responsibleGroup = "responsibleGroup";
		final var caseCategory = "caseCategory";
		final var caseStatus = "In Process";
		final var closureCode = "closureCode";
		final var noteType = NoteType.WORKNOTE;
		final var request = UpdateCaseRequest.create()
			.withCaseCategory(caseCategory)
			.withCaseStatus(caseStatus)
			.withClosureCode(closureCode)
			.withExternalCaseId(externalCaseId)
			.withNote(Note.create()
				.withText(noteText)
				.withType(noteType))
			.withResponsibleGroup(responsibleGroup);

		// Call
		caseService.updateCase(pobKey, caseId, request);

		// Verification
		verify(configurationServiceMock).validateCaseCategory(pobKey, caseCategory);
		verify(configurationServiceMock).validateClosureCode(pobKey, closureCode);
		verify(pobIntegrationMock).updateCase(eq(pobKey), pobPayloadCaptor.capture());
		processorListSpy.forEach(processor -> verify(processor, times(2)).shouldProcess(request));
		verify(falseProcessorMock, never()).preProcess(any(), any(), any(), any());
		verify(falseProcessorMock, never()).postProcess(any(), any(), any(), any());
		verify(trueProcessorMock).preProcess(eq(pobKey), eq(caseId), eq(request), any(PobPayload.class));
		verify(trueProcessorMock).postProcess(eq(pobKey), eq(caseId), eq(request), any(PobPayload.class));
		verifyNoMoreInteractions(pobIntegrationMock);

		final var pobPayloadValue = pobPayloadCaptor.getValue();
		assertThat(pobPayloadValue).isNotNull();
		assertThat(pobPayloadValue.getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(pobPayloadValue.getData()).isNotNull()
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_CASE_CATEGORY, caseCategory)
			.containsEntry(KEY_CASE_STATUS, caseStatus)
			.containsEntry(KEY_CLOSURE_CODE, closureCode)
			.containsEntry(KEY_EXTERNAL_CASE_ID, externalCaseId)
			.containsEntry(KEY_RESPONSIBLE_GROUP, responsibleGroup)
			.containsEntry(KEY_RESPONSIBLE, null);
		assertThat(pobPayloadValue.getMemo()).isNotNull();
		assertThat(pobPayloadValue.getMemo().get(NoteType.WORKNOTE.toValue()).getMemo()).isEqualTo(noteText + " | Status: 'In Process'");
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"Awaiting info", "Open", "Cancelled"
	})
	void updateCaseForKnownCubeStatuses(String incomingCaseStatus) {
		when(trueProcessorMock.shouldProcess(any())).thenReturn(true);

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var externalCaseId = "External-12345";
		final var noteText = "A minor note";
		final var responsibleGroup = "responsibleGroup";
		final var caseCategory = "caseCategory";
		final var closureCode = "closureCode";
		final var noteType = NoteType.SOLUTION;
		final var request = UpdateCaseRequest.create()
			.withCaseCategory(caseCategory)
			.withCaseStatus(incomingCaseStatus)
			.withClosureCode(closureCode)
			.withExternalCaseId(externalCaseId)
			.withNote(Note.create()
				.withText(noteText)
				.withType(noteType))
			.withResponsibleGroup(responsibleGroup);

		// Call
		caseService.updateCase(pobKey, caseId, request);

		// Verification
		verify(configurationServiceMock).validateCaseCategory(pobKey, caseCategory);
		verify(configurationServiceMock).validateClosureCode(pobKey, closureCode);

		if (!incomingCaseStatus.equals(SupportCenterStatus.AWAITING_INFO.getValue())) {
			verify(pobIntegrationMock, times(incomingCaseStatus.equals(SupportCenterStatus.RESOLVED.getValue()) ? 2 : 1)).updateCase(eq(pobKey), pobPayloadCaptor.capture());

			final var pobPayloadValue = pobPayloadCaptor.getValue();
			assertThat(pobPayloadValue).isNotNull();
			assertThat(pobPayloadValue.getType()).isEqualTo(DEFAULT_TYPE);
			assertThat(pobPayloadValue.getData()).isNotNull()
				.containsEntry(KEY_ID, caseId)
				.containsEntry(KEY_CASE_CATEGORY, caseCategory)
				.containsEntry(KEY_CASE_STATUS, CUSTOM_STATUS_MAP.get(incomingCaseStatus).getFirst().getAttributes().get(KEY_CASE_STATUS))
				.containsEntry(KEY_CLOSURE_CODE, closureCode)
				.containsEntry(KEY_EXTERNAL_CASE_ID, incomingCaseStatus.equals(SupportCenterStatus.CANCELLED.getValue()) ? null : externalCaseId)
				.containsEntry(KEY_RESPONSIBLE_GROUP, incomingCaseStatus.equals(SupportCenterStatus.CANCELLED.getValue()) ? "IT Support" : responsibleGroup)
				.containsEntry(KEY_RESPONSIBLE, null);
			assertThat(pobPayloadValue.getMemo()).isNotNull();
			assertThat(pobPayloadValue.getMemo().get(CUSTOM_STATUS_MAP.get(incomingCaseStatus).getFirst().getStatusNoteType().toValue()).getMemo()).isEqualTo("Status: '" + incomingCaseStatus + "'");
			assertThat(pobPayloadValue.getMemo().get(NoteType.SOLUTION.toValue()).getMemo()).isEqualTo(noteText);
		}

		processorListSpy.forEach(processor -> verify(processor, times(2)).shouldProcess(request));
		verify(falseProcessorMock, never()).preProcess(any(), any(), any(), any());
		verify(falseProcessorMock, never()).postProcess(any(), any(), any(), any());
		verify(trueProcessorMock).preProcess(eq(pobKey), eq(caseId), eq(request), any(PobPayload.class));
		verify(trueProcessorMock).postProcess(eq(pobKey), eq(caseId), eq(request), any(PobPayload.class));
		verifyNoMoreInteractions(pobIntegrationMock);
	}

	@Test
	void updateCaseForCubeStatusResolvedWillTriggerTwoPOBCalls() {
		when(trueProcessorMock.shouldProcess(any())).thenReturn(true);

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var noteText = "Unit replaced";
		final var caseStatus = "Resolved";
		final var noteType = NoteType.SOLUTION;
		final var serialNumber = "serialNumber";
		final var externalCaseId = "externalCaseID";
		final var request = UpdateCaseRequest.create()
			.withCaseStatus(caseStatus)
			.withNote(Note.create()
				.withText(noteText)
				.withType(noteType))
			.withExternalCaseId(externalCaseId)
			.withSerialNumber(serialNumber);

		// Call (this will trigger two calls to POB)
		caseService.updateCase(pobKey, caseId, request);

		// Verification
		verify(configurationServiceMock, never()).validateCaseCategory(any(), any());
		verify(pobIntegrationMock, times(2)).updateCase(eq(pobKey), pobPayloadCaptor.capture());
		processorListSpy.forEach(processor -> verify(processor, times(4)).shouldProcess(request));
		verify(falseProcessorMock, never()).preProcess(any(), any(), any(), any());
		verify(falseProcessorMock, never()).postProcess(any(), any(), any(), any());
		verify(trueProcessorMock, times(2)).preProcess(eq(pobKey), eq(caseId), eq(request), any(PobPayload.class));
		verify(trueProcessorMock, times(2)).postProcess(eq(pobKey), eq(caseId), eq(request), any(PobPayload.class));
		verifyNoMoreInteractions(pobIntegrationMock);

		final var pobPayloadValues = pobPayloadCaptor.getAllValues();
		assertThat(pobPayloadValues).hasSize(2);

		// Assert first call.
		assertThat(pobPayloadValues.getFirst().getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(pobPayloadValues.getFirst().getData()).isNotNull()
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_CASE_STATUS, CUSTOM_STATUS_MAP.get(caseStatus).getFirst().getAttributes().get(KEY_CASE_STATUS))
			.containsEntry(KEY_CLOSURE_CODE, CUSTOM_STATUS_MAP.get(caseStatus).getFirst().getAttributes().get(KEY_CLOSURE_CODE)) // First call contain closure code.
			.containsEntry(KEY_EXTERNAL_CASE_ID, ""); // First call should contain an empty string for external case id.
		assertThat(pobPayloadValues.getFirst().getMemo()).hasSize(2);
		assertThat(pobPayloadValues.getFirst().getMemo().get(CUSTOM_STATUS_MAP.get(caseStatus).getFirst().getStatusNoteType().toValue()).getMemo()).isEqualTo("Status: '" + caseStatus + "'");
		assertThat(pobPayloadValues.getFirst().getMemo().get(NoteType.SOLUTION.toValue()).getMemo()).isEqualTo(noteText);

		// Assert second call.
		assertThat(pobPayloadValues.get(1).getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(pobPayloadValues.get(1).getData()).isNotNull()
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_CASE_STATUS, CUSTOM_STATUS_MAP.get(caseStatus).get(1).getAttributes().get(KEY_CASE_STATUS))
			.containsEntry(KEY_EXTERNAL_CASE_ID, "") // Second call shouldn't contain any value of external case id.
			.doesNotContainKey(KEY_CLOSURE_CODE); // Second call shouldn't contain closure code.
		assertThat(pobPayloadValues.get(1).getMemo()).hasSize(1);
		assertThat(pobPayloadValues.get(1).getMemo().get(NoteType.SOLUTION.toValue()).getMemo()).isEqualTo(noteText);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"resolved", "RESOLVED", "rEsOlVeD", " resolved ", "\tResolved\n"
	})
	void updateCaseMatchesStatusWithoutRegardToCaseAndSurroundingWhitespace(final String incomingCaseStatus) {
		when(trueProcessorMock.shouldProcess(any())).thenReturn(true);

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var request = UpdateCaseRequest.create().withCaseStatus(incomingCaseStatus);

		// Call
		caseService.updateCase(pobKey, caseId, request);

		// Verification. The status is rewritten to the spelling in SupportCenterStatus before the processors see it.
		assertThat(request.getCaseStatus()).isEqualTo("Resolved");
		verify(pobIntegrationMock, times(2)).updateCase(eq(pobKey), pobPayloadCaptor.capture());
		processorListSpy.forEach(processor -> verify(processor, times(4)).shouldProcess(request));
		verify(trueProcessorMock, times(2)).preProcess(eq(pobKey), eq(caseId), eq(request), any(PobPayload.class));
		verify(trueProcessorMock, times(2)).postProcess(eq(pobKey), eq(caseId), eq(request), any(PobPayload.class));
		verifyNoMoreInteractions(pobIntegrationMock, trueProcessorMock, falseProcessorMock);
		verifyNoInteractions(configurationServiceMock);

		final var pobPayloadValues = pobPayloadCaptor.getAllValues();
		assertThat(pobPayloadValues).extracting(pobPayload -> pobPayload.getData().get(KEY_CASE_STATUS)).containsExactly("Solved", "Closed");
		assertThat(pobPayloadValues.getFirst().getMemo().get(NoteType.WORKNOTE.toValue()).getMemo()).isEqualTo("Status: 'Resolved'");
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"Processed", "Reserved", "Picking", "Despatched"
	})
	void updateCaseForKnownNetstatStatuses(String incomingCaseStatus) {
		when(trueProcessorMock.shouldProcess(any())).thenReturn(true);

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var externalCaseId = "External-12345";
		final var noteText = "A minor note";
		final var responsibleGroup = "responsibleGroup";
		final var caseCategory = "caseCategory";
		final var closureCode = "closureCode";
		final var noteType = NoteType.SOLUTION;
		final var request = UpdateCaseRequest.create()
			.withCaseCategory(caseCategory)
			.withCaseStatus(incomingCaseStatus)
			.withClosureCode(closureCode)
			.withExternalCaseId(externalCaseId)
			.withNote(Note.create()
				.withText(noteText)
				.withType(noteType))
			.withResponsibleGroup(responsibleGroup);

		// Call
		caseService.updateCase(pobKey, caseId, request);

		// Verification
		verify(configurationServiceMock).validateCaseCategory(pobKey, caseCategory);
		verify(configurationServiceMock).validateClosureCode(pobKey, closureCode);
		verify(pobIntegrationMock).updateCase(eq(pobKey), pobPayloadCaptor.capture());
		processorListSpy.forEach(processor -> verify(processor, times(2)).shouldProcess(request));
		verify(falseProcessorMock, never()).preProcess(any(), any(), any(), any());
		verify(falseProcessorMock, never()).postProcess(any(), any(), any(), any());
		verify(trueProcessorMock).preProcess(eq(pobKey), eq(caseId), eq(request), any(PobPayload.class));
		verify(trueProcessorMock).postProcess(eq(pobKey), eq(caseId), eq(request), any(PobPayload.class));
		verifyNoMoreInteractions(pobIntegrationMock);

		final var pobPayloadValue = pobPayloadCaptor.getValue();
		assertThat(pobPayloadValue).isNotNull();
		assertThat(pobPayloadValue.getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(pobPayloadValue.getData()).isNotNull()
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_CASE_CATEGORY, caseCategory)
			.containsEntry(KEY_CASE_STATUS, CUSTOM_STATUS_MAP.get(incomingCaseStatus).getFirst().getAttributes().get(KEY_CASE_STATUS))
			.containsEntry(KEY_CLOSURE_CODE, closureCode)
			.containsEntry(KEY_EXTERNAL_CASE_ID, externalCaseId)
			.containsEntry(KEY_RESPONSIBLE_GROUP, responsibleGroup)
			.containsEntry(KEY_RESPONSIBLE, null);
		assertThat(pobPayloadValue.getMemo()).isNotNull();
		assertThat(pobPayloadValue.getMemo().get(CUSTOM_STATUS_MAP.get(incomingCaseStatus).getFirst().getStatusNoteType().toValue()).getMemo()).isEqualTo("Status: '" + incomingCaseStatus + "'");
		assertThat(pobPayloadValue.getMemo().get(NoteType.SOLUTION.toValue()).getMemo()).isEqualTo(noteText);
	}

	@Test
	void updateCaseForUnknownStatus() {
		when(trueProcessorMock.shouldProcess(any())).thenReturn(true);

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var externalCaseId = "External-12345";
		final var noteText = "A minor note";
		final var responsibleGroup = "responsibleGroup";
		final var caseCategory = "caseCategory";
		final var closureCode = "closureCode";
		final var caseStatus = "This is an unknown status";
		final var noteType = NoteType.PROBLEM;
		final var request = UpdateCaseRequest.create()
			.withCaseCategory(caseCategory)
			.withCaseStatus(caseStatus)
			.withClosureCode(closureCode)
			.withExternalCaseId(externalCaseId)
			.withNote(Note.create()
				.withText(noteText)
				.withType(noteType))
			.withResponsibleGroup(responsibleGroup);

		// Call
		caseService.updateCase(pobKey, caseId, request);

		// Verification
		verify(configurationServiceMock).validateCaseCategory(pobKey, caseCategory);
		verify(configurationServiceMock).validateClosureCode(pobKey, closureCode);
		verify(pobIntegrationMock).updateCase(eq(pobKey), pobPayloadCaptor.capture());
		processorListSpy.forEach(processor -> verify(processor, times(2)).shouldProcess(request));
		verify(falseProcessorMock, never()).preProcess(any(), any(), any(), any());
		verify(falseProcessorMock, never()).postProcess(any(), any(), any(), any());
		verify(trueProcessorMock).preProcess(eq(pobKey), eq(caseId), eq(request), any(PobPayload.class));
		verify(trueProcessorMock).postProcess(eq(pobKey), eq(caseId), eq(request), any(PobPayload.class));
		verifyNoMoreInteractions(pobIntegrationMock);

		final var pobPayloadValue = pobPayloadCaptor.getValue();
		assertThat(pobPayloadValue).isNotNull();
		assertThat(pobPayloadValue.getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(pobPayloadValue.getData()).isNotNull()
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_CASE_CATEGORY, caseCategory)
			.containsEntry(KEY_CASE_STATUS, caseStatus)
			.containsEntry(KEY_CLOSURE_CODE, closureCode)
			.containsEntry(KEY_EXTERNAL_CASE_ID, externalCaseId)
			.containsEntry(KEY_RESPONSIBLE_GROUP, responsibleGroup)
			.containsEntry(KEY_RESPONSIBLE, null);
		assertThat(pobPayloadValue.getMemo()).isNotNull();
		assertThat(pobPayloadValue.getMemo().get(NoteType.WORKNOTE.toValue()).getMemo()).isEqualTo("Status: '" + caseStatus + "'");
		assertThat(pobPayloadValue.getMemo().get(NoteType.PROBLEM.toValue()).getMemo()).isEqualTo(noteText);
	}

	@Test
	void updateCaseForNetstatStatusDeliveredWillTriggerTwoPOBCalls() {
		when(trueProcessorMock.shouldProcess(any())).thenReturn(true);
		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var externalCaseId = "External-12345";
		final var noteText = "A minor note";
		final var responsibleGroup = "responsibleGroup";
		final var caseCategory = "caseCategory";
		final var caseStatus = "Delivered";
		final var noteType = NoteType.PROBLEM;
		final var request = UpdateCaseRequest.create()
			.withCaseCategory(caseCategory)
			.withCaseStatus(caseStatus)
			.withExternalCaseId(externalCaseId)
			.withNote(Note.create()
				.withText(noteText)
				.withType(noteType))
			.withResponsibleGroup(responsibleGroup);

		// Call (this will trigger two calls to POB)
		caseService.updateCase(pobKey, caseId, request);

		// Verification
		verify(configurationServiceMock).validateCaseCategory(pobKey, caseCategory);
		verify(pobIntegrationMock, times(2)).updateCase(eq(pobKey), pobPayloadCaptor.capture());
		processorListSpy.forEach(processor -> verify(processor, atLeastOnce()).shouldProcess(request));
		verify(falseProcessorMock, never()).preProcess(any(), any(), any(), any());
		verify(falseProcessorMock, never()).postProcess(any(), any(), any(), any());
		verify(trueProcessorMock, times(2)).preProcess(eq(pobKey), eq(caseId), eq(request), any(PobPayload.class));
		verify(trueProcessorMock, times(2)).postProcess(eq(pobKey), eq(caseId), eq(request), any(PobPayload.class));
		verifyNoMoreInteractions(pobIntegrationMock);

		final var pobPayloadValues = pobPayloadCaptor.getAllValues();
		assertThat(pobPayloadValues).hasSize(2);

		// Assert first call.
		assertThat(pobPayloadValues.getFirst().getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(pobPayloadValues.getFirst().getData()).isNotNull()
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_CASE_CATEGORY, caseCategory)
			.containsEntry(KEY_CASE_STATUS, CUSTOM_STATUS_MAP.get(caseStatus).getFirst().getAttributes().get(KEY_CASE_STATUS))
			.containsEntry(KEY_CLOSURE_CODE, CUSTOM_STATUS_MAP.get(caseStatus).getFirst().getAttributes().get(KEY_CLOSURE_CODE)) // First call contain closure code.
			.containsEntry(KEY_EXTERNAL_CASE_ID, externalCaseId)
			.containsEntry(KEY_RESPONSIBLE_GROUP, responsibleGroup)
			.containsEntry(KEY_RESPONSIBLE, null);
		assertThat(pobPayloadValues.getFirst().getMemo()).isNotNull();
		assertThat(pobPayloadValues.getFirst().getMemo().get(CUSTOM_STATUS_MAP.get(caseStatus).getFirst().getStatusNoteType().toValue()).getMemo()).isEqualTo("Beställning levererad");
		assertThat(pobPayloadValues.getFirst().getMemo().get(NoteType.PROBLEM.toValue()).getMemo()).isEqualTo(noteText);

		// Assert second call.
		assertThat(pobPayloadValues.get(1).getType()).isEqualTo(DEFAULT_TYPE);
		assertThat(pobPayloadValues.get(1).getData()).isNotNull()
			.containsEntry(KEY_ID, caseId)
			.containsEntry(KEY_CASE_CATEGORY, caseCategory)
			.containsEntry(KEY_CASE_STATUS, CUSTOM_STATUS_MAP.get(caseStatus).get(1).getAttributes().get(KEY_CASE_STATUS))
			.containsEntry(KEY_EXTERNAL_CASE_ID, externalCaseId)
			.containsEntry(KEY_RESPONSIBLE_GROUP, responsibleGroup)
			.containsEntry(KEY_RESPONSIBLE, null)
			.doesNotContainKey(KEY_CLOSURE_CODE); // Second call doesn't contain closure code.
	}

	@Test
	void updateCaseValidationFailsDueToBadCaseCategory() {
		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var externalCaseId = "External-12345";
		final var noteText = "Note";
		final var responsibleGroup = "responsibleGroup";
		final var caseCategory = "caseCategory";
		final var caseStatus = "In Process";
		final var closureCode = "closureCode";
		final var noteType = NoteType.PROBLEM;
		final var request = UpdateCaseRequest.create()
			.withCaseCategory(caseCategory)
			.withCaseStatus(caseStatus)
			.withClosureCode(closureCode)
			.withExternalCaseId(externalCaseId)
			.withNote(Note.create()
				.withText(noteText)
				.withType(noteType))
			.withResponsibleGroup(responsibleGroup);

		// Mock
		doThrow(Problem.valueOf(NOT_FOUND, "Could not find caseCategory")).when(configurationServiceMock).validateCaseCategory(pobKey, caseCategory);

		// Call
		assertThrows(ThrowableProblem.class, () -> caseService.updateCase(pobKey, caseId, request));

		// Verification
		verify(configurationServiceMock).validateCaseCategory(pobKey, caseCategory);
		verify(configurationServiceMock, never()).validateClosureCode(any(), any());
		verifyNoInteractions(pobIntegrationMock, falseProcessorMock, trueProcessorMock);
	}

	@Test
	void updateCaseValidationFailsDueToBadClosureCode() {

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var externalCaseId = "External-12345";
		final var noteText = "Note";
		final var responsibleGroup = "responsibleGroup";
		final var caseCategory = "caseCategory";
		final var caseStatus = "In Process";
		final var closureCode = "closureCode";
		final var noteType = NoteType.PROBLEM;
		final var request = UpdateCaseRequest.create()
			.withCaseCategory(caseCategory)
			.withCaseStatus(caseStatus)
			.withClosureCode(closureCode)
			.withExternalCaseId(externalCaseId)
			.withNote(Note.create()
				.withText(noteText)
				.withType(noteType))
			.withResponsibleGroup(responsibleGroup);

		// Mock
		doThrow(Problem.valueOf(NOT_FOUND, "Could not find closureCode")).when(configurationServiceMock).validateClosureCode(pobKey, closureCode);

		// Call
		assertThrows(ThrowableProblem.class, () -> caseService.updateCase(pobKey, caseId, request));

		// Verification
		verify(configurationServiceMock).validateCaseCategory(pobKey, caseCategory);
		verify(configurationServiceMock).validateClosureCode(pobKey, closureCode);
		verifyNoInteractions(pobIntegrationMock, falseProcessorMock, trueProcessorMock);
	}

	@Test
	void updateCaseWhenAccessoriesSerialNumberIsMissingInPob() {
		final var request = UpdateCaseRequest.create().withCaseStatus("DeliveredAccessories").withSerialNumber("serialNumber");

		processorListSpy.add(new SerialNumberProcessor(pobIntegrationMock, configurationServiceMock));
		when(configurationServiceMock.findSerialNumberId("pobKey", "serialNumber")).thenReturn(Optional.empty());

		caseService.updateCase("pobKey", "12345", request);

		verify(pobIntegrationMock, times(2)).updateCase(eq("pobKey"), pobPayloadCaptor.capture());
		verifyNoMoreInteractions(pobIntegrationMock);
		assertThat(pobPayloadCaptor.getAllValues())
			.allSatisfy(pobPayload -> assertThat(pobPayload.getData()).doesNotContainKeys(KEY_CI_INFO, KEY_CI_INFO2))
			.extracting(pobPayload -> pobPayload.getData().get(KEY_CASE_STATUS))
			.containsExactly(STATUS_SOLVED, STATUS_CLOSED);
	}

	/**
	 * Dummy test processors for verifying calls to processor methods
	 */

	private static class FalseProcessor implements ProcessorInterface {

		@Override
		public boolean shouldProcess(UpdateCaseRequest updateCaseRequest) {
			return false;
		}

		@Override
		public void preProcess(String pobKey, String caseId, UpdateCaseRequest updateCaseRequest, PobPayload pobPayload) {
			// Do nothing
		}

		@Override
		public void postProcess(String pobKey, String caseId, UpdateCaseRequest updateCaseRequest, PobPayload pobPayload) {
			// Do nothing
		}
	}

	private static class TrueProcessor implements ProcessorInterface {

		@Override
		public boolean shouldProcess(UpdateCaseRequest updateCaseRequest) {
			return true;
		}

		@Override
		public void preProcess(String pobKey, String caseId, UpdateCaseRequest updateCaseRequest, PobPayload pobPayload) {
			// Do nothing
		}

		@Override
		public void postProcess(String pobKey, String caseId, UpdateCaseRequest updateCaseRequest, PobPayload pobPayload) {
			// Do nothing
		}
	}
}
