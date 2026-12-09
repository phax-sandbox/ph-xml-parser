/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.xmlparser.benchmark;

import java.nio.charset.StandardCharsets;
import java.util.Random;

import org.jspecify.annotations.NonNull;

/**
 * Deterministic benchmark documents (fixed seeds). Each document is about the given size.
 *
 * @author Philip Helger
 */
public final class BenchData
{
  private static final String [] WORDS = { "lorem",
                                           "ipsum",
                                           "dolor",
                                           "sit",
                                           "amet",
                                           "consectetur",
                                           "adipiscing",
                                           "elit",
                                           "sed",
                                           "do",
                                           "eiusmod",
                                           "tempor",
                                           "incididunt",
                                           "ut",
                                           "labore",
                                           "et",
                                           "dolore",
                                           "magna",
                                           "aliqua" };
  private static final String [] NAMES = { "M\u00fcller", "Dupont", "Svensson", "Nowak", "Garc\u00eda", "Smith" };
  private static final String [] SIZES = { "S", "M", "L", "XL" };
  private static final String [] COLOURS = { "red", "green", "blue", "grey", "black" };
  private static final String CJK = "数据库系统文档中文字符测试表格记录";

  private BenchData ()
  {}

  private static void _words (@NonNull final StringBuilder aSB, @NonNull final Random aRandom, final int n)
  {
    for (int i = 0; i < n; i++)
    {
      if (i > 0)
        aSB.append (' ');
      aSB.append (WORDS[aRandom.nextInt (WORDS.length)]);
    }
  }

  /**
   * @return A business document of about 5 KB in the style of a UBL invoice, with namespaces
   */
  @NonNull
  public static String invoice ()
  {
    final Random aRandom = new Random (1);
    final StringBuilder aSB = new StringBuilder ();
    aSB.append ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
    aSB.append ("<Invoice xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\"\n" +
                "         xmlns:cac=\"urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2\"\n" +
                "         xmlns:cbc=\"urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2\">\n");
    aSB.append ("  <cbc:CustomizationID>urn:cen.eu:en16931:2017#compliant#urn:fdc:peppol.eu:2017:poacc:billing:3.0</cbc:CustomizationID>\n");
    aSB.append ("  <cbc:ProfileID>urn:fdc:peppol.eu:2017:poacc:billing:01:1.0</cbc:ProfileID>\n");
    aSB.append ("  <cbc:ID>INV-2026-0001</cbc:ID>\n  <cbc:IssueDate>2026-12-09</cbc:IssueDate>\n");
    aSB.append ("  <cbc:DocumentCurrencyCode>EUR</cbc:DocumentCurrencyCode>\n");
    aSB.append ("  <cac:AccountingSupplierParty>\n    <cac:Party>\n      <cbc:EndpointID schemeID=\"0088\">7300010000001</cbc:EndpointID>\n" +
                "      <cac:PartyName>\n        <cbc:Name>Seller Company &amp; Sons</cbc:Name>\n      </cac:PartyName>\n" +
                "      <cac:PostalAddress>\n        <cbc:StreetName>Main street 1</cbc:StreetName>\n        <cbc:CityName>Vienna</cbc:CityName>\n" +
                "        <cbc:PostalZone>1010</cbc:PostalZone>\n        <cac:Country><cbc:IdentificationCode>AT</cbc:IdentificationCode></cac:Country>\n" +
                "      </cac:PostalAddress>\n    </cac:Party>\n  </cac:AccountingSupplierParty>\n");
    for (int i = 1; i <= 12; i++)
    {
      aSB.append ("  <cac:InvoiceLine>\n    <cbc:ID>").append (i).append ("</cbc:ID>\n");
      aSB.append ("    <cbc:InvoicedQuantity unitCode=\"C62\">").append (aRandom.nextInt (100)).append ("</cbc:InvoicedQuantity>\n");
      aSB.append ("    <cbc:LineExtensionAmount currencyID=\"EUR\">").append (aRandom.nextInt (10000) / 100.0).append ("</cbc:LineExtensionAmount>\n");
      aSB.append ("    <cac:Item>\n      <cbc:Name>");
      _words (aSB, aRandom, 3);
      aSB.append ("</cbc:Name>\n      <cac:ClassifiedTaxCategory>\n        <cbc:ID>S</cbc:ID>\n        <cbc:Percent>20</cbc:Percent>\n" +
                  "      </cac:ClassifiedTaxCategory>\n    </cac:Item>\n  </cac:InvoiceLine>\n");
    }
    aSB.append ("</Invoice>\n");
    return aSB.toString ();
  }

  /**
   * @param nSize
   *        Approximate size in characters
   * @return Data oriented document: many small records with attributes and short text
   */
  @NonNull
  public static String records (final int nSize)
  {
    final Random aRandom = new Random (2);
    final StringBuilder aSB = new StringBuilder (nSize + 1024);
    aSB.append ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<records>\n");
    int nID = 0;
    while (aSB.length () < nSize)
    {
      aSB.append ("  <record id=\"r").append (nID++).append ("\" type=\"").append (WORDS[aRandom.nextInt (WORDS.length)]).append ("\">\n");
      aSB.append ("    <name>");
      _words (aSB, aRandom, 2);
      aSB.append ("</name>\n    <amount currency=\"EUR\">").append (aRandom.nextInt (1_000_000) / 100.0).append ("</amount>\n");
      aSB.append ("    <date>2026-").append (1 + aRandom.nextInt (12)).append ('-').append (1 + aRandom.nextInt (28)).append ("</date>\n");
      aSB.append ("    <flag/>\n  </record>\n");
    }
    aSB.append ("</records>\n");
    return aSB.toString ();
  }

  /**
   * @param nSize
   *        Approximate size in characters
   * @return Text oriented document: paragraphs with some inline markup
   */
  @NonNull
  public static String prose (final int nSize)
  {
    final Random aRandom = new Random (3);
    final StringBuilder aSB = new StringBuilder (nSize + 1024);
    aSB.append ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<book>\n");
    while (aSB.length () < nSize)
    {
      aSB.append ("<chapter title=\"");
      _words (aSB, aRandom, 3);
      aSB.append ("\">\n");
      for (int i = 0; i < 10; i++)
      {
        aSB.append ("<p>");
        _words (aSB, aRandom, 30 + aRandom.nextInt (60));
        aSB.append (" <em>");
        _words (aSB, aRandom, 2);
        aSB.append ("</em> ");
        _words (aSB, aRandom, 20);
        aSB.append (" &amp; ");
        _words (aSB, aRandom, 10);
        aSB.append (".</p>\n");
      }
      aSB.append ("</chapter>\n");
    }
    aSB.append ("</book>\n");
    return aSB.toString ();
  }

  /**
   * @param nSize
   *        Approximate size in characters
   * @return Attribute heavy document: empty elements with five attributes each
   */
  @NonNull
  public static String attributes (final int nSize)
  {
    final Random aRandom = new Random (4);
    final StringBuilder aSB = new StringBuilder (nSize + 1024);
    aSB.append ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<transactions xmlns=\"urn:bank\">\n");
    int nID = 0;
    while (aSB.length () < nSize)
      aSB.append ("  <tx id=\"")
         .append (nID++)
         .append ("\" from=\"AT")
         .append (aRandom.nextInt (1_000_000))
         .append ("\" to=\"DE")
         .append (aRandom.nextInt (1_000_000))
         .append ("\" amount=\"")
         .append (aRandom.nextInt (100000) / 100.0)
         .append ("\" note=\"")
         .append (WORDS[aRandom.nextInt (WORDS.length)])
         .append ("\"/>\n");
    aSB.append ("</transactions>\n");
    return aSB.toString ();
  }

  /**
   * @param nSize
   *        Approximate size in characters
   * @return Data document with Chinese text (3 UTF-8 bytes per character)
   */
  @NonNull
  public static String cjk (final int nSize)
  {
    final Random aRandom = new Random (5);
    final StringBuilder aSB = new StringBuilder (nSize + 1024);
    aSB.append ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<文档>\n");
    while (aSB.length () < nSize)
    {
      aSB.append ("  <记录 名=\"");
      for (int i = 0; i < 4; i++)
        aSB.append (CJK.charAt (aRandom.nextInt (CJK.length ())));
      aSB.append ("\">");
      for (int i = 0; i < 40; i++)
        aSB.append (CJK.charAt (aRandom.nextInt (CJK.length ())));
      aSB.append ("</记录>\n");
    }
    aSB.append ("</文档>\n");
    return aSB.toString ();
  }

  private static void _nestedSection (@NonNull final StringBuilder aSB,
                                      @NonNull final Random aRandom,
                                      @NonNull final String sIndent,
                                      @NonNull final String sID,
                                      final int nLevel)
  {
    aSB.append (sIndent).append ("<section id=\"").append (sID).append ("\" level=\"").append (nLevel).append ("\">\n");
    aSB.append (sIndent).append ("  <title>");
    _words (aSB, aRandom, 2 + aRandom.nextInt (4));
    aSB.append ("</title>\n");
    if (aRandom.nextInt (8) == 0)
      aSB.append (sIndent).append ("  <!-- reviewed by ").append (NAMES[aRandom.nextInt (NAMES.length)]).append (" -->\n");
    final int nItems = aRandom.nextInt (4);
    for (int i = 0; i < nItems; i++)
    {
      final String sItemIndent = sIndent + "  ";
      aSB.append (sItemIndent)
         .append ("<item sku=\"")
         .append (sID)
         .append ('-')
         .append (i)
         .append ("\" meta:created=\"2026-")
         .append (1 + aRandom.nextInt (12))
         .append ('-')
         .append (1 + aRandom.nextInt (28))
         .append ("\" meta:author=\"")
         .append (NAMES[aRandom.nextInt (NAMES.length)])
         .append ("\">\n");
      aSB.append (sItemIndent).append ("  <name>");
      _words (aSB, aRandom, 2);
      aSB.append ("</name>\n");
      aSB.append (sItemIndent).append ("  <description>");
      _words (aSB, aRandom, 5 + aRandom.nextInt (20));
      aSB.append (" <b>");
      _words (aSB, aRandom, 1);
      aSB.append ("</b> ");
      _words (aSB, aRandom, 3);
      if (aRandom.nextInt (4) == 0)
        aSB.append (" &amp; caf\u00e9");
      aSB.append (".</description>\n");
      aSB.append (sItemIndent)
         .append ("  <price currency=\"EUR\">")
         .append (aRandom.nextInt (100_000) / 100.0)
         .append ("</price>\n");
      aSB.append (sItemIndent).append ("  <tags>");
      final int nTags = 1 + aRandom.nextInt (4);
      for (int t = 0; t < nTags; t++)
        aSB.append ("<tag>").append (WORDS[aRandom.nextInt (WORDS.length)]).append ("</tag>");
      aSB.append ("</tags>\n");
      aSB.append (sItemIndent).append ("  <variants>\n");
      final int nVariants = aRandom.nextInt (4);
      for (int v = 0; v < nVariants; v++)
        aSB.append (sItemIndent)
           .append ("    <variant size=\"")
           .append (SIZES[aRandom.nextInt (SIZES.length)])
           .append ("\" colour=\"")
           .append (COLOURS[aRandom.nextInt (COLOURS.length)])
           .append ("\"><stock>")
           .append (aRandom.nextInt (500))
           .append ("</stock></variant>\n");
      aSB.append (sItemIndent).append ("  </variants>\n");
      aSB.append (sItemIndent).append ("</item>\n");
    }
    // Fewer subsections the deeper the level: average depth about 4, maximum 9
    if (nLevel < 9)
    {
      final int nSubSections = aRandom.nextInt (nLevel <= 2 ? 5 : nLevel <= 5 ? 3 : 2);
      for (int i = 0; i < nSubSections; i++)
        _nestedSection (aSB, aRandom, sIndent + "  ", sID + "." + i, nLevel + 1);
    }
    aSB.append (sIndent).append ("</section>\n");
  }

  /**
   * @param nSize
   *        Approximate size in characters
   * @return Deeply nested catalogue with two namespaces: departments with sections nested up to 9
   *         levels, items with attributes, mixed content, comments, a few non-ASCII characters
   */
  @NonNull
  public static String nested (final int nSize)
  {
    final Random aRandom = new Random (6);
    final StringBuilder aSB = new StringBuilder (nSize + 64 * 1024);
    aSB.append ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
    aSB.append ("<catalogue xmlns=\"urn:example:catalogue\" xmlns:meta=\"urn:example:meta\" version=\"1.0\">\n");
    int nDepartment = 0;
    while (aSB.length () < nSize)
    {
      aSB.append ("  <department id=\"d").append (nDepartment).append ("\" name=\"");
      _words (aSB, aRandom, 2);
      aSB.append ("\">\n");
      final int nSections = 1 + aRandom.nextInt (5);
      for (int i = 0; i < nSections; i++)
        _nestedSection (aSB, aRandom, "    ", "d" + nDepartment + "." + i, 1);
      aSB.append ("  </department>\n");
      nDepartment++;
    }
    aSB.append ("</catalogue>\n");
    return aSB.toString ();
  }

  /**
   * @param sName
   *        Document name
   * @return The bytes of the named document
   */
  public static byte @NonNull [] getBytes (@NonNull final String sName)
  {
    final int nSize = 2 * 1024 * 1024;
    return switch (sName)
    {
      case "invoice" -> invoice ().getBytes (StandardCharsets.UTF_8);
      case "records" -> records (nSize).getBytes (StandardCharsets.UTF_8);
      case "prose" -> prose (nSize).getBytes (StandardCharsets.UTF_8);
      case "attributes" -> attributes (nSize).getBytes (StandardCharsets.UTF_8);
      case "cjk" -> cjk (nSize / 2).getBytes (StandardCharsets.UTF_8);
      case "nested-50mb" -> nested (50 * 1024 * 1024).getBytes (StandardCharsets.UTF_8);
      case "records-utf16" -> records (nSize).replace ("encoding=\"UTF-8\"", "encoding=\"UTF-16\"").getBytes (StandardCharsets.UTF_16);
      case "records-latin1" -> records (nSize).replace ("encoding=\"UTF-8\"", "encoding=\"ISO-8859-1\"").getBytes (StandardCharsets.ISO_8859_1);
      default -> throw new IllegalArgumentException ("Unknown document " + sName);
    };
  }
}
