/*******************************************************************************
 * Copyright (c) 2017 Intuit
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * 	http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *******************************************************************************/
package com.intuit.ipp.serialization;

import java.io.IOException;
import java.util.Iterator;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.module.jakarta.xmlbind.JakartaXmlBindAnnotationIntrospector;
import jakarta.xml.bind.JAXBElement;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.Version;
import com.fasterxml.jackson.databind.introspect.JacksonAnnotationIntrospector;
import com.fasterxml.jackson.databind.module.SimpleModule;
//import com.fasterxml.jackson.module.jaxb.JaxbAnnotationIntrospector;
import com.fasterxml.jackson.databind.introspect.AnnotationIntrospectorPair;

import com.intuit.ipp.data.BatchItemResponse;
import com.intuit.ipp.data.CDCResponse;
import com.intuit.ipp.data.CustomFieldDefinition;
import com.intuit.ipp.data.Fault;
import com.intuit.ipp.data.IntuitEntity;
import com.intuit.ipp.data.ObjectFactory;
import com.intuit.ipp.data.QueryResponse;
import com.intuit.ipp.data.Report;
import com.intuit.ipp.util.Logger;

/**
 * Custom deserializer class to handle BatchItemResponse while unmarshall
 *
 */
public class BatchItemResponseDeserializer extends JsonDeserializer<BatchItemResponse> {
    /**
     * IntuitResponseDeserializeHelper instance
     */
    private IntuitResponseDeserializerHelper intuitResponseDeserializerHelper = new IntuitResponseDeserializerHelper();

    /**
	 * logger instance
	 */
	private static final org.slf4j.Logger LOG = Logger.getLogger();
	
	/**
	 * variable FAULT
	 */
	private static final String FAULT = "Fault";
	
	/**
	 * variable REPORT
	 */
	private static final String REPORT = "Report";
	
	/**
	 * variable BID
	 */
	private static final String BID = "bId";
	
	/**
	 * variable QUERYRESPONSE
	 */
	private static final String QUERYRESPONSE = "QueryResponse";
	
	/**
	 * variable CDC_QUERY_RESPONSE
	 */
	private static final String CDC_QUERY_RESPONSE = "CDCResponse";
	
	/**
	 * variable objFactory
	 */
	private ObjectFactory objFactory = new ObjectFactory();

	/**
	 * the object mapper, shared across threads so it must not be reconfigured after creation
	 */
	private static final ObjectMapper mapper = createObjectMapper();

	/**
	 * the object mapper for QueryResponse, shared across threads so it must not be reconfigured after creation
	 */
	private static final ObjectMapper queryResponseMapper = createObjectMapper("QueryResponseDeserializer",
			QueryResponse.class, new QueryResponseDeserializer());

	/**
	 * the object mapper for CDCResponse, shared across threads so it must not be reconfigured after creation
	 */
	private static final ObjectMapper cdcQueryResponseMapper = createObjectMapper("CDCQueryResponseDeserializer",
			CDCResponse.class, new CDCQueryResponseDeserializer());

	/**
	 * {@inheritDoc}}
	 */
	@SuppressWarnings("deprecation")
	@Override
	public BatchItemResponse deserialize(JsonParser jp, DeserializationContext desContext) throws IOException {
		//Read the QueryResponse as a tree
		JsonNode jn = jp.readValueAsTree();

		//Create the QueryResponse to be returned
		BatchItemResponse qr = new BatchItemResponse();

		//Iterate over the field names
		Iterator<String> ite = jn.fieldNames();

		while (ite.hasNext()) {
			String key = ite.next();

			//Attributes
			if (key.equalsIgnoreCase(FAULT)) {
				qr.setFault(mapper.treeToValue(jn.get(FAULT), Fault.class));
				continue;
			} else if (key.equalsIgnoreCase(REPORT)) {
				qr.setReport(mapper.treeToValue(jn.get(REPORT), Report.class));
			} else if (key.equalsIgnoreCase(BID)) {
				qr.setBId(jn.get(BID).textValue());
			} else if (key.equals(QUERYRESPONSE)) {
				qr.setQueryResponse(getQueryResponse(jn.get(key)));
			} else if (key.equals(CDC_QUERY_RESPONSE)) {
				qr.setCDCResponse(getCDCQueryResponse(jn.get(key)));
			} else {
                // It has to be an IntuitEntity
				String entity = key;
				LOG.debug("entity key : " + key);
				if (JsonResourceTypeLocator.lookupType(entity) != null) {
					Object intuitType = mapper.treeToValue(jn.get(key), JsonResourceTypeLocator.lookupType(entity));
					if (intuitType instanceof IntuitEntity) {
                        intuitResponseDeserializerHelper.updateBigDecimalScale((IntuitEntity) intuitType);
						JAXBElement<? extends IntuitEntity> intuitObject = objFactory
								.createIntuitObject((IntuitEntity) intuitType);
						qr.setIntuitObject(intuitObject);
					}
				}
			}
		}
		return qr;
	}

	/**
	 * Method to deserialize the QueryResponse object
	 * 
	 * @param jsonNode
	 * @return QueryResponse
	 */
	private QueryResponse getQueryResponse(JsonNode jsonNode) throws IOException {
		return queryResponseMapper.treeToValue(jsonNode, QueryResponse.class);
	}
	
	/**
	 * Method to deserialize the CDCQueryResponse object
	 * 
	 * @param jsonNode
	 * @return CDCResponse
	 */
	private CDCResponse getCDCQueryResponse(JsonNode jsonNode) throws IOException {
		return cdcQueryResponseMapper.treeToValue(jsonNode, CDCResponse.class);
	}

	/**
	 * Method to create the object mapper
	 * 
	 * @return ObjectMapper the object mapper
	 */
	@SuppressWarnings("deprecation")
	private static ObjectMapper createObjectMapper() {
		ObjectMapper objectMapper = new ObjectMapper();
		objectMapper.configure(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS,true);
		//Make the mapper JAXB annotations aware
		AnnotationIntrospector primary = new JakartaXmlBindAnnotationIntrospector();
		AnnotationIntrospector secondary = new JacksonAnnotationIntrospector();
		AnnotationIntrospector pair = new AnnotationIntrospectorPair(primary, secondary);
		objectMapper.setAnnotationIntrospector(pair);
		objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
		registerModulesForCustomFieldDef(objectMapper);
		return objectMapper;
	}

	/**
	 * Method to create an object mapper that uses the given custom deserializer
	 * 
	 * @param moduleName the module name
	 * @param type the type to deserialize
	 * @param deserializer the custom deserializer
	 * @return ObjectMapper the object mapper
	 */
	private static <T> ObjectMapper createObjectMapper(String moduleName, Class<T> type, JsonDeserializer<T> deserializer) {
		ObjectMapper objectMapper = new ObjectMapper();

		SimpleModule simpleModule = new SimpleModule(moduleName, new Version(1, 0, 0, null));
		simpleModule.addDeserializer(type, deserializer);

		objectMapper.registerModule(simpleModule);
		return objectMapper;
	}
	
	/**
	 * Method to add custom deserializer for CustomFieldDefinition
	 * 
	 * @param objectMapper the Jackson object mapper
	 */
	private static void registerModulesForCustomFieldDef(ObjectMapper objectMapper) {
		SimpleModule simpleModule = new SimpleModule("CustomFieldDefinition", new Version(1, 0, 0, null));
		simpleModule.addDeserializer(CustomFieldDefinition.class, new CustomFieldDefinitionDeserializer());
		objectMapper.registerModule(simpleModule);
	}
}
