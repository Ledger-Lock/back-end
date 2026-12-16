package tech.eyadsharkawy.ledgerlock.integration.aquaco;

import java.io.StringReader;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/** XXE-hardened SOAP XML helper for AquaCo request construction and response parsing. */
public final class SoapXml {

  public static final String NS = "http://aquaco.example/water";

  private SoapXml() {}

  /** Wraps a SOAP body fragment in the AquaCo SOAP envelope. */
  public static String envelope(String bodyXml) {
    return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
        + "<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\" xmlns:aq=\""
        + NS
        + "\">"
        + "<soap:Body>"
        + bodyXml
        + "</soap:Body></soap:Envelope>";
  }

  /** Builds a single escaped AquaCo XML element. */
  public static String el(String name, String value) {
    return "<aq:" + name + ">" + escape(value) + "</aq:" + name + ">";
  }

  /** Escapes XML special characters. */
  public static String escape(String value) {
    if (value == null) {
      return "";
    }
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;");
  }

  /** Parses an XML document with DOCTYPE and external entity resolution disabled. */
  public static Document parse(String xml) {
    try {
      DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
      factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
      factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
      factory.setNamespaceAware(true);
      factory.setXIncludeAware(false);
      factory.setExpandEntityReferences(false);
      DocumentBuilder builder = factory.newDocumentBuilder();
      return builder.parse(new InputSource(new StringReader(xml)));
    } catch (Exception ex) {
      throw new IllegalArgumentException("Malformed XML", ex);
    }
  }

  /** Returns whether any element with {@code localName} exists in the parsed document. */
  public static boolean has(Document doc, String localName) {
    return doc.getElementsByTagNameNS("*", localName).getLength() > 0;
  }

  /** Returns the text content of the first element matching {@code localName}, or {@code null}. */
  public static String text(Document doc, String localName) {
    NodeList list = doc.getElementsByTagNameNS("*", localName);
    return list.getLength() == 0 ? null : list.item(0).getTextContent();
  }
}
