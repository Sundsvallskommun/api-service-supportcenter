package se.sundsvall.supportcenter.service.processor;

import generated.client.pob.PobMemo;
import generated.client.pob.PobPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.supportcenter.api.model.UpdateCaseRequest;
import se.sundsvall.supportcenter.integration.pob.POBIntegration;
import se.sundsvall.supportcenter.service.ConfigurationService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static se.sundsvall.supportcenter.api.model.enums.NoteType.SOLUTION;
import static se.sundsvall.supportcenter.service.SupportCenterStatus.DELIVERED_ACCESSORIES;
import static se.sundsvall.supportcenter.service.SupportCenterStatus.RESOLVED;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_CASE_STATUS;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_CI_INFO;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_CI_INFO2;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.KEY_SHOP_CI_NAME;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.STATUS_CLOSED;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.STATUS_SOLVED;

@ExtendWith(MockitoExtension.class)
class SerialNumberProcessorTest {

	@Mock
	private POBIntegration pobIntegrationMock;

	@Mock
	private ConfigurationService configurationServiceMock;

	@Mock
	private PobPayload pobPayloadMock;

	@Mock
	private Map<String, Object> mapMock;

	@InjectMocks
	private SerialNumberProcessor processor;

	@Test
	void isAssignableFrom() {
		assertThat(ProcessorInterface.class).isAssignableFrom(processor.getClass());
	}

	@Test
	void hasComponentAnnotation() {
		assertThat(processor.getClass().getAnnotation(Component.class)).isNotNull();
	}

	@Test
	void shouldProcess() {
		assertThat(processor.shouldProcess(UpdateCaseRequest.create())).isTrue();
		assertThat(processor.shouldProcess(null)).isFalse();
	}

	@Test
	void preProcessWhenSerialNumberDiffersFromExisting() {

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var serialNumber = "serialNumber";
		final var serialNumberId = "123456789";
		final var request = UpdateCaseRequest.create().withSerialNumber(serialNumber);

		// Set up existingCase to match this jsonPath: $['Data']['CIInfo.Ci']['Data']['SerialNumber']
		when(pobIntegrationMock.getCase(pobKey, caseId)).thenReturn(new PobPayload().data(Map.of("CIInfo.Ci", Map.of("Data", Map.of("SerialNumber", "xxx-111")))));
		when(configurationServiceMock.getSerialNumberId(pobKey, serialNumber)).thenReturn(serialNumberId);
		when(pobPayloadMock.getData()).thenReturn(mapMock);

		// Call
		processor.preProcess(pobKey, caseId, request, pobPayloadMock);

		// Verification
		verify(configurationServiceMock, never()).validateCaseCategory(any(), any());
		verify(configurationServiceMock, never()).validateClosureCode(any(), any());
		verify(configurationServiceMock).getSerialNumberId(pobKey, serialNumber);
		verify(pobIntegrationMock).getCase(pobKey, caseId);
		verify(pobPayloadMock).getData();
		verify(mapMock).put(KEY_CI_INFO2, serialNumberId);
		verifyNoMoreInteractions(configurationServiceMock, pobIntegrationMock, pobPayloadMock, mapMock);
	}

	@Test
	void preProcessWhenSerialNumberIsIdenticalToExistingSerialNumber() {

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var serialNumber = "serialNumber";
		final var serialNumberId = "123456789";
		final var request = UpdateCaseRequest.create().withSerialNumber(serialNumber);

		// Set up existingCase to match this jsonPath: $['Data']['CIInfo.Ci']['Data']['SerialNumber']
		when(pobIntegrationMock.getCase(pobKey, caseId)).thenReturn(new PobPayload().data(Map.of("CIInfo.Ci", Map.of("Data", Map.of("SerialNumber", serialNumber)))));
		when(configurationServiceMock.getSerialNumberId(pobKey, serialNumber)).thenReturn(serialNumberId);
		when(pobPayloadMock.getData()).thenReturn(mapMock);

		// Call
		processor.preProcess(pobKey, caseId, request, pobPayloadMock);

		// Verification
		verify(configurationServiceMock).getSerialNumberId(pobKey, serialNumber);
		verify(pobIntegrationMock).getCase(pobKey, caseId);
		verify(pobPayloadMock).getData();
		verify(mapMock).put(KEY_CI_INFO, serialNumberId);
		verifyNoMoreInteractions(configurationServiceMock, pobIntegrationMock, pobPayloadMock, mapMock);
	}

	@Test
	void preProcessWithSerialNumberWhenThereIsNoExistingSerialNumber() {

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var serialNumber = "serialNumber";
		final var serialNumberId = "123456789";
		final var request = UpdateCaseRequest.create().withSerialNumber(serialNumber);

		when(pobIntegrationMock.getCase(pobKey, caseId)).thenReturn(new PobPayload()); // I.e. no existing "CIInfo.Ci"
		when(configurationServiceMock.getSerialNumberId(pobKey, serialNumber)).thenReturn(serialNumberId);
		when(pobPayloadMock.getData()).thenReturn(mapMock);

		// Call
		processor.preProcess(pobKey, caseId, request, pobPayloadMock);

		// Verification
		verify(configurationServiceMock).getSerialNumberId(pobKey, serialNumber);
		verify(pobIntegrationMock).getCase(pobKey, caseId);
		verify(pobPayloadMock).getData();
		verify(mapMock).put(KEY_CI_INFO, serialNumberId);
		verifyNoMoreInteractions(configurationServiceMock, pobIntegrationMock, pobPayloadMock, mapMock);
	}

	@Test
	void preProcessWhenBlankSerialNumber() {

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var serialNumber = " ";
		final var request = UpdateCaseRequest.create().withSerialNumber(serialNumber);

		// Call
		processor.preProcess(pobKey, caseId, request, pobPayloadMock);

		// Verification
		verify(configurationServiceMock, never()).getSerialNumberId(any(), any());
		verify(pobIntegrationMock, never()).getCase(any(), any());
		verifyNoMoreInteractions(configurationServiceMock, pobIntegrationMock, pobPayloadMock, mapMock);
	}

	@Test
	void preProcessAppendsHardwareSwapNoteToSolutionSentBySupplier() {

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var serialNumber = "serialNumber";
		final var serialNumberId = "123456789";
		final var request = UpdateCaseRequest.create().withSerialNumber(serialNumber).withCaseStatus(RESOLVED.getValue());
		final var pobPayload = new PobPayload()
			.data(new HashMap<>(Map.of(KEY_CASE_STATUS, STATUS_SOLVED, KEY_SHOP_CI_NAME, "WB12345NY")))
			.memo(new HashMap<>(Map.of(SOLUTION.toValue(), new PobMemo().memo("Enheten utbytt"))));

		when(pobIntegrationMock.getCase(pobKey, caseId)).thenReturn(existingCase("xxx-111", "WB10123"));
		when(configurationServiceMock.getSerialNumberId(pobKey, serialNumber)).thenReturn(serialNumberId);

		// Call
		processor.preProcess(pobKey, caseId, request, pobPayload);

		// Verification
		assertThat(pobPayload.getData()).containsEntry(KEY_CI_INFO2, serialNumberId);
		assertThat(pobPayload.getMemo().get(SOLUTION.toValue()).getMemo()).isEqualTo("Enheten utbytt. WB10123 har bytts mot WB12345NY");
		verify(configurationServiceMock).getSerialNumberId(pobKey, serialNumber);
		verify(pobIntegrationMock).getCase(pobKey, caseId);
		verifyNoMoreInteractions(configurationServiceMock, pobIntegrationMock);
	}

	@Test
	void preProcessAddsHardwareSwapNoteWhenSupplierSentNoSolution() {

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var serialNumber = "serialNumber";
		final var serialNumberId = "123456789";
		final var request = UpdateCaseRequest.create().withSerialNumber(serialNumber).withCaseStatus(RESOLVED.getValue());
		final var pobPayload = new PobPayload().data(new HashMap<>(Map.of(KEY_CASE_STATUS, STATUS_SOLVED, KEY_SHOP_CI_NAME, "WB12345NY")));

		when(pobIntegrationMock.getCase(pobKey, caseId)).thenReturn(existingCase("xxx-111", "WB10123"));
		when(configurationServiceMock.getSerialNumberId(pobKey, serialNumber)).thenReturn(serialNumberId);

		// Call
		processor.preProcess(pobKey, caseId, request, pobPayload);

		// Verification
		assertThat(pobPayload.getMemo().get(SOLUTION.toValue()).getMemo()).isEqualTo("WB10123 har bytts mot WB12345NY");
		verify(configurationServiceMock).getSerialNumberId(pobKey, serialNumber);
		verify(pobIntegrationMock).getCase(pobKey, caseId);
		verifyNoMoreInteractions(configurationServiceMock, pobIntegrationMock);
	}

	@Test
	void preProcessAddsNoHardwareSwapNoteWhenPayloadStatusIsNotSolved() {

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var serialNumber = "serialNumber";
		final var request = UpdateCaseRequest.create().withSerialNumber(serialNumber).withCaseStatus(RESOLVED.getValue());
		final var pobPayload = new PobPayload().data(new HashMap<>(Map.of(KEY_CASE_STATUS, STATUS_CLOSED, KEY_SHOP_CI_NAME, "WB12345NY")));

		when(pobIntegrationMock.getCase(pobKey, caseId)).thenReturn(existingCase("xxx-111", "WB10123"));
		when(configurationServiceMock.getSerialNumberId(pobKey, serialNumber)).thenReturn("123456789");

		// Call
		processor.preProcess(pobKey, caseId, request, pobPayload);

		// Verification
		assertThat(pobPayload.getMemo()).doesNotContainKey(SOLUTION.toValue());
	}

	@Test
	void preProcessAddsNoHardwareSwapNoteWhenReplacedHardwareNameIsMissing() {

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var serialNumber = "serialNumber";
		final var request = UpdateCaseRequest.create().withSerialNumber(serialNumber).withCaseStatus(RESOLVED.getValue());
		final var pobPayload = new PobPayload().data(new HashMap<>(Map.of(KEY_CASE_STATUS, STATUS_SOLVED, KEY_SHOP_CI_NAME, "WB12345NY")));

		when(pobIntegrationMock.getCase(pobKey, caseId)).thenReturn(existingCase("xxx-111", null));
		when(configurationServiceMock.getSerialNumberId(pobKey, serialNumber)).thenReturn("123456789");

		// Call
		processor.preProcess(pobKey, caseId, request, pobPayload);

		// Verification
		assertThat(pobPayload.getMemo()).doesNotContainKey(SOLUTION.toValue());
	}

	@Test
	void preProcessAddsNoHardwareSwapNoteWhenHardwareNameIsMissing() {

		// Parameter values
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var serialNumber = "serialNumber";
		final var request = UpdateCaseRequest.create().withSerialNumber(serialNumber).withCaseStatus(RESOLVED.getValue());
		final var pobPayload = new PobPayload().data(new HashMap<>(Map.of(KEY_CASE_STATUS, STATUS_SOLVED)));

		when(pobIntegrationMock.getCase(pobKey, caseId)).thenReturn(existingCase("xxx-111", "WB10123"));
		when(configurationServiceMock.getSerialNumberId(pobKey, serialNumber)).thenReturn("123456789");

		// Call
		processor.preProcess(pobKey, caseId, request, pobPayload);

		// Verification
		assertThat(pobPayload.getMemo()).doesNotContainKey(SOLUTION.toValue());
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void preProcessWhenAccessoriesSerialNumberIsMissingInPob(final CapturedOutput output) {
		final var request = UpdateCaseRequest.create().withCaseStatus(DELIVERED_ACCESSORIES.getValue()).withSerialNumber("serialNumber");
		final var pobPayload = new PobPayload().data(new HashMap<>(Map.of(KEY_CASE_STATUS, STATUS_SOLVED)));

		when(configurationServiceMock.findSerialNumberId("pobKey", "serialNumber")).thenReturn(Optional.empty());

		processor.preProcess("pobKey", "12345", request, pobPayload);

		assertThat(pobPayload.getData()).containsOnlyKeys(KEY_CASE_STATUS);
		assertThat(output).contains("Serial number 'serialNumber' is missing in POB, no configuration item is linked to case '12345'");
		verifyNoInteractions(pobIntegrationMock);
		verifyNoMoreInteractions(configurationServiceMock);
	}

	@Test
	void preProcessWhenAccessoriesSerialNumberExistsAndCaseHasNoHardware() {
		final var request = UpdateCaseRequest.create().withCaseStatus(DELIVERED_ACCESSORIES.getValue()).withSerialNumber("serialNumber");
		final var pobPayload = new PobPayload().data(new HashMap<>());

		when(configurationServiceMock.findSerialNumberId("pobKey", "serialNumber")).thenReturn(Optional.of("123456789"));
		when(pobIntegrationMock.getCase("pobKey", "12345")).thenReturn(new PobPayload());

		processor.preProcess("pobKey", "12345", request, pobPayload);

		assertThat(pobPayload.getData()).containsOnly(Map.entry(KEY_CI_INFO, "123456789"));
	}

	@Test
	void preProcessWhenAccessoriesSerialNumberExistsAndCaseHasOtherHardware() {
		final var request = UpdateCaseRequest.create().withCaseStatus(DELIVERED_ACCESSORIES.getValue()).withSerialNumber("serialNumber");
		final var pobPayload = new PobPayload().data(new HashMap<>());

		when(configurationServiceMock.findSerialNumberId("pobKey", "serialNumber")).thenReturn(Optional.of("123456789"));
		when(pobIntegrationMock.getCase("pobKey", "12345")).thenReturn(existingCase("xxx-111", null));

		processor.preProcess("pobKey", "12345", request, pobPayload);

		assertThat(pobPayload.getData()).containsOnly(Map.entry(KEY_CI_INFO2, "123456789"));
	}

	@Test
	void preProcessWhenAccessoriesLookupFails() {
		final var request = UpdateCaseRequest.create().withCaseStatus(DELIVERED_ACCESSORIES.getValue()).withSerialNumber("serialNumber");
		final var problem = Problem.valueOf(BAD_GATEWAY, "POB failed");

		when(configurationServiceMock.findSerialNumberId("pobKey", "serialNumber")).thenThrow(problem);

		assertThatThrownBy(() -> processor.preProcess("pobKey", "12345", request, pobPayloadMock)).isSameAs(problem);
		verifyNoInteractions(pobIntegrationMock, pobPayloadMock);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {
		"Delivered", "DeliveredIT", "Resolved"
	})
	void preProcessWhenSerialNumberIsMissingInPobForOtherStatuses(final String caseStatus) {
		final var request = UpdateCaseRequest.create().withCaseStatus(caseStatus).withSerialNumber("serialNumber");
		final var problem = Problem.valueOf(BAD_REQUEST, "No ID for serialNumber");

		when(configurationServiceMock.getSerialNumberId("pobKey", "serialNumber")).thenThrow(problem);

		assertThatThrownBy(() -> processor.preProcess("pobKey", "12345", request, pobPayloadMock)).isSameAs(problem);
		verifyNoInteractions(pobIntegrationMock, pobPayloadMock);
	}

	/**
	 * Creates a case matching the jsonPaths $['Data']['CIInfo.Ci']['Data']['SerialNumber'] and
	 * $['Data']['CIInfo.Ci']['Data']['OptionalNumber'], i.e. the serial number and the theft marking of the hardware
	 * currently registered on the case.
	 */
	private static PobPayload existingCase(String serialNumber, String hardwareName) {
		final var ciData = new HashMap<String, Object>();
		ciData.put("SerialNumber", serialNumber);
		ciData.put("OptionalNumber", hardwareName);

		return new PobPayload().data(Map.of("CIInfo.Ci", Map.of("Data", ciData)));
	}

	@Test
	void postProcess() {
		final var pobKey = "pobKey";
		final var caseId = "12345";
		final var request = UpdateCaseRequest.create();

		processor.postProcess(pobKey, caseId, request, pobPayloadMock);

		verifyNoInteractions(configurationServiceMock, pobIntegrationMock, pobPayloadMock, mapMock);
	}

}
