package se.sundsvall.supportcenter.service.mapper;

import generated.client.pob.PobMemo;
import generated.client.pob.PobPayload;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import se.sundsvall.supportcenter.api.model.Note;
import se.sundsvall.supportcenter.api.model.UpdateCaseRequest;
import se.sundsvall.supportcenter.api.model.enums.NoteType;

import static java.lang.String.format;
import static java.time.LocalDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.util.Collections.emptyList;
import static java.util.Collections.emptyMap;
import static java.util.Objects.isNull;
import static java.util.Objects.nonNull;
import static java.util.Optional.ofNullable;
import static org.apache.commons.lang3.StringUtils.isNotBlank;
import static se.sundsvall.supportcenter.service.SupportCenterStatus.DELIVERED_ACCESSORIES;
import static se.sundsvall.supportcenter.service.SupportCenterStatus.DELIVERED_IT;
import static se.sundsvall.supportcenter.service.mapper.CommonMapper.toMemo;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.CUSTOM_STATUS_MAP;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.DEFAULT_TYPE;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.DELIVERED_STATUSES;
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
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.NOTE_ACCESSORIES_SENT;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.NOTE_DELIVERED;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.NOTE_DELIVERED_PART;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.NOTE_SERIAL_NUMBER_SENT_PART;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.NOTE_STATUS_PART;
import static se.sundsvall.supportcenter.service.mapper.constant.CaseMapperConstants.NOTE_THEFT_MARKING_PART;

public final class UpdateCaseMapper {

	private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

	private UpdateCaseMapper() {}

	public static List<PobPayload> toPobPayloads(String caseId, UpdateCaseRequest updateCaseRequest) {

		if (isNotBlank(updateCaseRequest.getCaseStatus())) {
			return toPobPayloadsWhenStatusIsPresent(caseId, updateCaseRequest);
		}

		return List.of(new PobPayload()
			.links(emptyList())
			.type(DEFAULT_TYPE)
			.data(toData(caseId, updateCaseRequest))
			.memo(toMemo(updateCaseRequest.getNote())));
	}

	private static List<PobPayload> toPobPayloadsWhenStatusIsPresent(String caseId, UpdateCaseRequest updateCaseRequest) {

		// Fetch custom mapping for this status.
		final var customStatusMappings = CUSTOM_STATUS_MAP.get(updateCaseRequest.getCaseStatus());
		if (nonNull(customStatusMappings)) {

			// There is a custom mapping for this status.
			return customStatusMappings.stream()
				.map(customStatusMapping -> {

					// Create data-map and put all extra attributes in this map (overwrite if the keys already exists).
					final var dataMap = toData(caseId, updateCaseRequest);

					dataMap.putAll(customStatusMapping.getAttributes());

					// Create note if status note type has been set in the custom mapping in CaseMapperConstants class
					final var statusNote = createStatusNote(customStatusMapping.getStatusNoteType(), updateCaseRequest, (String) dataMap.get(KEY_SHOP_CI_NAME));

					return new PobPayload()
						.links(emptyList())
						.type(DEFAULT_TYPE)
						.data(dataMap)
						.memo(toMemos(statusNote, toMemo(updateCaseRequest.getNote())));
				})
				.toList();
		}
		// There was no custom mapping for this status. Create a PobPayload with a worknote containing the status.
		// The delivered note is only created from a custom mapping, so no CI name is needed here.
		return List.of(new PobPayload()
			.links(emptyList())
			.type(DEFAULT_TYPE)
			.data(toData(caseId, updateCaseRequest))
			.memo(toMemos(createStatusNote(NoteType.WORKNOTE, updateCaseRequest, null), toMemo(updateCaseRequest.getNote()))));
	}

	private static Map<String, Object> toData(String caseId, UpdateCaseRequest updateCaseRequest) {
		final var dataMap = new HashMap<String, Object>();
		ofNullable(caseId).ifPresent(value -> dataMap.put(KEY_ID, value));
		ofNullable(updateCaseRequest.getCaseCategory()).ifPresent(value -> dataMap.put(KEY_CASE_CATEGORY, value));
		ofNullable(updateCaseRequest.getCaseStatus()).ifPresent(value -> {
			// If it's "DeliveredIT" as caseStatus add it to ActionId with DeliveredIT and the time for it.
			// This will give it a change flag in POB
			if (value.equals(DELIVERED_IT.getValue())) {
				dataMap.put(KEY_ACTION_ID, DELIVERED_IT.getValue() + ";" + DATE_TIME_FORMATTER.format(now(systemDefault())));
			}
			dataMap.put(KEY_CASE_STATUS, value);
		});
		ofNullable(updateCaseRequest.getClosureCode()).ifPresent(value -> dataMap.put(KEY_CLOSURE_CODE, value));
		ofNullable(updateCaseRequest.getHardwareName()).ifPresent(value -> dataMap.put(KEY_SHOP_CI_NAME, value));
		ofNullable(updateCaseRequest.getExternalCaseId()).ifPresent(value -> dataMap.put(KEY_EXTERNAL_CASE_ID, value));
		ofNullable(updateCaseRequest.getResponsibleGroup()).ifPresent(value -> {
			dataMap.put(KEY_RESPONSIBLE, null); // Responsible must be cleared if ResponsibleGroup is set.
			dataMap.put(KEY_RESPONSIBLE_GROUP, value);
		});
		ofNullable(updateCaseRequest.getImeiNumber()).ifPresent(value -> dataMap.put(KEY_SHOP_CI_NAME, value));
		ofNullable(updateCaseRequest.getModelName()).ifPresent(value -> dataMap.put(KEY_ITEM_NAME, value));
		return dataMap;
	}

	/**
	 * Creates a Map of PobMemo:s from a Note.
	 * 
	 * If an existing map is provided, the new note will be merged into according to this algorithm:
	 * 
	 * <pre>
	 * - If a PobMemo exists with the same type as the provided Note: append note to existing text.
	 * - If no PobMemo exists with the same type as the provided Note: Create new PobMemo and add to the returned map.
	 * </pre>
	 * 
	 * @param  note  the note to convert into a PobMemo.
	 * @param  memos a Map with any existing (newly created) PobMemo:s.
	 * @return       a new Map with the created PobMemo and all existing ones (i.e. already added in the provided map).
	 */
	private static Map<String, PobMemo> toMemos(Note note, Map<String, PobMemo> memos) {
		if (isNull(note)) {
			return memos; // If note is null, just return incoming memo map
		}

		final var memoMap = new HashMap<>(ofNullable(memos).orElse(emptyMap()));
		final var memoType = note.getType().toValue();

		// Fetch existing memo by note-type (if any)
		ofNullable(memoMap.get(memoType)).ifPresentOrElse(

			// If a note with this memo-key is present: append the new note to the existing text.
			existingMemo -> existingMemo.memo(existingMemo.getMemo() + " | " + note.getText()),

			// Else: create a new PobMemo and add it to existing memo-map.
			() -> memoMap.putAll(toMemo(note)));

		return memoMap;
	}

	/**
	 * Creates a note of note type
	 * 
	 * @param  noteType          the notetype to use
	 * @param  updateCaseRequest the request with the status to be used
	 * @param  ciName            the CI name (i.e. hardware name or IMEI number) to include in the delivered note
	 * @return                   a note instance representing sent in parameters
	 */
	private static Note createStatusNote(NoteType noteType, UpdateCaseRequest updateCaseRequest, String ciName) {
		if (isNull(noteType)) {
			return null;
		}

		return Note.create().withType(noteType).withText(createStatusNoteText(updateCaseRequest, ciName));
	}

	/**
	 * Creates the text of the status note. A delivered status gets a delivery text, with the theft marking when the CI
	 * name is known, and every other status gets the status itself. Delivered accessories have a text of their own.
	 *
	 * @param  updateCaseRequest the request with the status to be used
	 * @param  ciName            the CI name (i.e. hardware name or IMEI number) to include in the delivered note
	 * @return                   the text of the status note
	 */
	private static String createStatusNoteText(UpdateCaseRequest updateCaseRequest, String ciName) {
		final var caseStatus = updateCaseRequest.getCaseStatus();
		if (DELIVERED_ACCESSORIES.getValue().equals(caseStatus)) {
			return createAccessoriesNoteText(updateCaseRequest.getSerialNumber(), ciName);
		}
		if (!DELIVERED_STATUSES.contains(caseStatus)) {
			return format(NOTE_STATUS_PART, caseStatus);
		}
		if (isNotBlank(ciName)) {
			return format(NOTE_DELIVERED_PART, ciName);
		}

		return NOTE_DELIVERED;
	}

	private static String createAccessoriesNoteText(String serialNumber, String ciName) {
		final var text = new StringBuilder(NOTE_ACCESSORIES_SENT);
		if (isNotBlank(serialNumber)) {
			text.append(format(NOTE_SERIAL_NUMBER_SENT_PART, serialNumber));
		}
		if (isNotBlank(ciName)) {
			text.append(format(NOTE_THEFT_MARKING_PART, ciName));
		}

		return text.toString();
	}
}
