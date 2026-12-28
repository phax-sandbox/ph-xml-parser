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
package com.helger.xmlparser.parser;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;
import org.xml.sax.SAXParseException;

import com.helger.base.string.StringReplace;
import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;

/**
 * Property based tests of the expansion of internal general entities. The reference model is built
 * structurally while the document is generated, from XML 1.0 sections 4.4 and 4.5 and the
 * attribute value normalisation of section 3.3.3, without parsing any text: every piece of an
 * entity value knows its literal form, its replacement text (character references expanded,
 * general entity references bypassed, line ends normalised), the SAX events it gives when included
 * in content and the normalised text it gives when included in an attribute value (white space
 * characters become spaces, character references are not normalised, a replacement text with '&lt;'
 * is never referenced there). The same model counts the entity expansions (one per reference to an
 * internal general entity, nested references included; character references and predefined
 * entities are not counted) and the expanded sizes (length of the replacement text of each
 * expanded entity), which are compared with the limits of {@link XmlParserSettings}.
 *
 * @author Philip Helger
 */
public final class EntityExpansionPropertyTest
{
  /** Where a piece is written */
  private enum EContext
  {
    /** In the literal of an entity declaration */
    ENTITY_VALUE,
    /** In the literal of an entity declaration, inside an element (no further markup) */
    ENTITY_VALUE_INNER,
    /** In the content of the document */
    CONTENT,
    /** In the content of the document, inside an element (no further markup) */
    CONTENT_INNER,
    /** In an attribute value in double quotes in the document */
    ATTRIBUTE;

    boolean isEntityValue ()
    {
      return this == ENTITY_VALUE || this == ENTITY_VALUE_INNER;
    }

    boolean isMarkupAllowed ()
    {
      return this == ENTITY_VALUE || this == CONTENT;
    }
  }

  /** A piece of text with all its forms; also used for complete entity values */
  private static final class Piece
  {
    /** As written */
    private final String m_sLiteral;
    /** The part of the replacement text (only for entity values) */
    private final String m_sReplacement;
    /** The SAX events when included in content */
    private final List <String> m_aEvents;
    /** The normalised text when included in an attribute value; null if forbidden there */
    private final String m_sAttrValue;
    /** The number of entity expansions */
    private final int m_nExpansions;
    /** The total size of all expanded replacement texts */
    private final long m_nExpandedSize;
    /** The largest expanded replacement text */
    private final int m_nMaxEntitySize;

    Piece (@NonNull final String sLiteral,
           @NonNull final String sReplacement,
           @NonNull final List <String> aEvents,
           @Nullable final String sAttrValue,
           final int nExpansions,
           final long nExpandedSize,
           final int nMaxEntitySize)
    {
      m_sLiteral = sLiteral;
      m_sReplacement = sReplacement;
      m_aEvents = aEvents;
      m_sAttrValue = sAttrValue;
      m_nExpansions = nExpansions;
      m_nExpandedSize = nExpandedSize;
      m_nMaxEntitySize = nMaxEntitySize;
    }
  }

  /** A declared entity */
  private static final class Entity
  {
    private final String m_sName;
    private final Piece m_aValue;

    Entity (@NonNull final String sName, @NonNull final Piece aValue)
    {
      m_sName = sName;
      m_aValue = aValue;
    }
  }

  /** A generated document with its expected results and the parser parameters */
  private static final class DocSample
  {
    private final String m_sXml;
    private final List <String> m_aExpectedEvents;
    private final int m_nExpansions;
    private final long m_nExpandedSize;
    private final int m_nMaxEntitySize;
    private final EParserFlavour m_eFlavour;
    private final int m_nBufferSize;
    private final int m_nChunk;

    DocSample (@NonNull final String sXml,
               @NonNull final List <String> aExpectedEvents,
               final int nExpansions,
               final long nExpandedSize,
               final int nMaxEntitySize,
               @NonNull final EParserFlavour eFlavour,
               final int nBufferSize,
               final int nChunk)
    {
      m_sXml = sXml;
      m_aExpectedEvents = aExpectedEvents;
      m_nExpansions = nExpansions;
      m_nExpandedSize = nExpandedSize;
      m_nMaxEntitySize = nMaxEntitySize;
      m_eFlavour = eFlavour;
      m_nBufferSize = nBufferSize;
      m_nChunk = nChunk;
    }

    @Override
    public String toString ()
    {
      return m_eFlavour +
             ", buffer " +
             m_nBufferSize +
             ", chunk " +
             m_nChunk +
             ", expansions " +
             m_nExpansions +
             ", size " +
             m_nExpandedSize +
             ", max " +
             m_nMaxEntitySize +
             ": " +
             m_sXml.replace ("\r", "\\r").replace ("\n", "\\n").replace ("\t", "\\t");
    }
  }

  /**
   * Literal text fragments; "\r" and "\r\n" become "\n" (section 2.11). A single CR is always
   * followed by another character, so that it cannot form a CR LF with the next fragment.
   */
  private static final String [] TEXT_FRAGMENTS = { "a", "b", " ", "\t", "\n", "\r\n", "\rb", ">", "'", "é", "😀" };

  /** Character references as written and the referenced character, usable everywhere */
  private static final String [] [] CHAR_REFS = { { "&#65;", "A" },
                                                  { "&#x20;", " " },
                                                  { "&#9;", "\t" },
                                                  { "&#10;", "\n" },
                                                  { "&#13;", "\r" },
                                                  { "&#37;", "%" },
                                                  { "&#34;", "\"" },
                                                  { "&#x3E;", ">" },
                                                  { "&#x1F600;", "😀" } };

  /** Character references to '&lt;' and '&amp;': not in an entity literal (markup there) */
  private static final String [] [] MARKUP_CHAR_REFS = { { "&#60;", "<" }, { "&#38;", "&" } };

  /** The predefined entities */
  private static final String [] [] PREDEFINED = { { "&lt;", "<" },
                                                   { "&gt;", ">" },
                                                   { "&amp;", "&" },
                                                   { "&quot;", "\"" },
                                                   { "&apos;", "'" } };

  private static final int MAX_ENTITIES = 6;
  private static final int MAX_ENTITY_PIECES = 4;

  @NonNull
  private static String _normaliseLineEnds (@NonNull final String s)
  {
    return StringReplace.replaceAll (s.replace ("\r\n", "\n"), '\r', '\n');
  }

  /**
   * @return The text with every white space character replaced by a space (section 3.3.3, for
   *         characters that are not the result of a character reference)
   */
  @NonNull
  private static String _whiteSpaceToSpace (@NonNull final String s)
  {
    return StringReplace.replaceAll (StringReplace.replaceAll (StringReplace.replaceAll (s, '\t', ' '), '\n', ' '), '\r', ' ');
  }

  @NonNull
  private static List <String> _text (@NonNull final String s)
  {
    final List <String> ret = new ArrayList <> ();
    if (!s.isEmpty ())
      ret.add ("T[" + s + "]");
    return ret;
  }

  @NonNull
  private static Piece _simple (@NonNull final String sLiteral,
                                @NonNull final String sReplacement,
                                @NonNull final String sContentText,
                                @NonNull final String sAttrValue)
  {
    return new Piece (sLiteral, sReplacement, _text (sContentText), sAttrValue, 0, 0, 0);
  }

  @NonNull
  private static List <String> _concat (@NonNull final List <String> a, @NonNull final List <String> b)
  {
    final List <String> ret = new ArrayList <> (a);
    ret.addAll (b);
    return ret;
  }

  /**
   * @return The concatenation of the pieces
   */
  @NonNull
  private static Piece _join (@NonNull final List <Piece> aPieces)
  {
    final StringBuilder aLiteral = new StringBuilder ();
    final StringBuilder aReplacement = new StringBuilder ();
    final List <String> aEvents = new ArrayList <> ();
    StringBuilder aAttr = new StringBuilder ();
    int nExpansions = 0;
    long nSize = 0;
    int nMax = 0;
    for (final Piece aPiece : aPieces)
    {
      aLiteral.append (aPiece.m_sLiteral);
      aReplacement.append (aPiece.m_sReplacement);
      aEvents.addAll (aPiece.m_aEvents);
      if (aAttr != null)
      {
        if (aPiece.m_sAttrValue == null)
          aAttr = null;
        else
          aAttr.append (aPiece.m_sAttrValue);
      }
      nExpansions += aPiece.m_nExpansions;
      nSize += aPiece.m_nExpandedSize;
      nMax = Math.max (nMax, aPiece.m_nMaxEntitySize);
    }
    return new Piece (aLiteral.toString (),
                      aReplacement.toString (),
                      aEvents,
                      aAttr == null ? null : aAttr.toString (),
                      nExpansions,
                      nSize,
                      nMax);
  }

  /**
   * @return The piece of a reference to the entity
   */
  @NonNull
  private static Piece _reference (@NonNull final Entity aEntity)
  {
    final Piece aValue = aEntity.m_aValue;
    final String sRef = "&" + aEntity.m_sName + ";";
    final int nSize = aValue.m_sReplacement.length ();
    return new Piece (sRef,
                      sRef,
                      aValue.m_aEvents,
                      aValue.m_sAttrValue,
                      1 + aValue.m_nExpansions,
                      nSize + aValue.m_nExpandedSize,
                      Math.max (nSize, aValue.m_nMaxEntitySize));
  }

  @NonNull
  private static Piece _markup (@NonNull final ChoiceSequence aCS,
                                @NonNull final EContext eContext,
                                @NonNull final List <Entity> aEntities)
  {
    final boolean bEntityValue = eContext.isEntityValue ();
    switch (Generators.ints (0, 4).generate (aCS).intValue ())
    {
      case 0:
      {
        // empty element tag; in an entity literal the '<' may also come from a character reference
        final String sLiteral = bEntityValue && Generators.booleans ().generate (aCS).booleanValue () ? "&#60;i/>" : "<i/>";
        final List <String> aEvents = new ArrayList <> ();
        aEvents.add ("<i>");
        aEvents.add ("</i>");
        return new Piece (sLiteral, "<i/>", aEvents, null, 0, 0, 0);
      }
      case 1:
      {
        final EContext eInner = bEntityValue ? EContext.ENTITY_VALUE_INNER : EContext.CONTENT_INNER;
        final Piece aInner = _pieces (aCS, eInner, aEntities, 3);
        final List <String> aEvents = new ArrayList <> ();
        aEvents.add ("<b>");
        aEvents.addAll (aInner.m_aEvents);
        aEvents.add ("</b>");
        return new Piece ("<b>" + aInner.m_sLiteral + "</b>",
                          "<b>" + aInner.m_sReplacement + "</b>",
                          aEvents,
                          null,
                          aInner.m_nExpansions,
                          aInner.m_nExpandedSize,
                          aInner.m_nMaxEntitySize);
      }
      case 2:
        return new Piece ("<!--c-x-->", "<!--c-x-->", new ArrayList <> (), null, 0, 0, 0);
      case 3:
      {
        final List <String> aEvents = new ArrayList <> ();
        aEvents.add ("PI[pi|d &amp; x]");
        return new Piece ("<?pi d &amp; x?>", "<?pi d &amp; x?>", aEvents, null, 0, 0, 0);
      }
      default:
        // CDATA section: in an entity literal the '&' must be written as a character reference
        return new Piece (bEntityValue ? "<![CDATA[x<&#38;y]]>" : "<![CDATA[x<&y]]>",
                          "<![CDATA[x<&y]]>",
                          _text ("x<&y"),
                          null,
                          0,
                          0,
                          0);
    }
  }

  @NonNull
  private static Piece _piece (@NonNull final ChoiceSequence aCS,
                               @NonNull final EContext eContext,
                               @NonNull final List <Entity> aEntities)
  {
    final boolean bEntityValue = eContext.isEntityValue ();
    final boolean bAttr = eContext == EContext.ATTRIBUTE;
    // References only to entities that may be used here
    final List <Entity> aUsable = new ArrayList <> ();
    for (final Entity aEntity : aEntities)
      if (!bAttr || aEntity.m_aValue.m_sAttrValue != null)
        aUsable.add (aEntity);
    final int nKind = Generators.ints (0, 5).generate (aCS).intValue ();
    switch (nKind)
    {
      case 0:
      {
        final String sFrag = Generators.of (TEXT_FRAGMENTS).generate (aCS);
        final String sNorm = _normaliseLineEnds (sFrag);
        return _simple (sFrag, sNorm, sNorm, _whiteSpaceToSpace (sNorm));
      }
      case 1:
      {
        // character reference
        final boolean bMarkupChar = !bEntityValue && Generators.booleans ().generate (aCS).booleanValue ();
        final String [] aRef = Generators.of (bMarkupChar ? MARKUP_CHAR_REFS : CHAR_REFS).generate (aCS);
        if (bEntityValue)
        {
          // expanded in the literal: the character is part of the replacement text and normalised
          // like a literal character in an attribute value
          return _simple (aRef[0], aRef[1], aRef[1], _whiteSpaceToSpace (aRef[1]));
        }
        return _simple (aRef[0], aRef[0], aRef[1], aRef[1]);
      }
      case 2:
      {
        if (bEntityValue)
        {
          // escaped character reference: the replacement text contains the reference
          final boolean bMarkupChar = Generators.booleans ().generate (aCS).booleanValue ();
          final String [] aRef = Generators.of (bMarkupChar ? MARKUP_CHAR_REFS : CHAR_REFS).generate (aCS);
          return _simple ("&#38;" + aRef[0].substring (1), aRef[0], aRef[1], aRef[1]);
        }
        final String [] aRef = Generators.of (PREDEFINED).generate (aCS);
        return _simple (aRef[0], aRef[0], aRef[1], aRef[1]);
      }
      case 3:
      {
        // predefined entity: bypassed in an entity literal
        final String [] aRef = Generators.of (PREDEFINED).generate (aCS);
        final String sLiteral = bEntityValue && Generators.booleans ().generate (aCS).booleanValue () ? "&#38;" +
                                                                                                        aRef[0].substring (1)
                                                                                                      : aRef[0];
        return _simple (sLiteral, aRef[0], aRef[1], aRef[1]);
      }
      case 4:
        if (!aUsable.isEmpty ())
          return _reference (aUsable.get (Generators.ints (0, aUsable.size () - 1).generate (aCS).intValue ()));
        return _simple ("x", "x", "x", "x");
      default:
        if (eContext.isMarkupAllowed ())
          return _markup (aCS, eContext, aEntities);
        return _simple ("y", "y", "y", "y");
    }
  }

  @NonNull
  private static Piece _pieces (@NonNull final ChoiceSequence aCS,
                                @NonNull final EContext eContext,
                                @NonNull final List <Entity> aEntities,
                                final int nMax)
  {
    final List <Piece> aPieces = Generators.lists ( (IGenerator <Piece>) aChoices -> _piece (aChoices, eContext, aEntities),
                                                    0,
                                                    nMax)
                                           .generate (aCS);
    return _join (aPieces);
  }

  /**
   * Creates the generator of documents.
   *
   * @param bReferenceAll
   *        <code>true</code> to reference every entity in the content, so that every declared
   *        entity is expanded at least once
   */
  @NonNull
  private static IGenerator <DocSample> _docs (final boolean bReferenceAll)
  {
    return aCS -> {
      final List <Entity> aEntities = new ArrayList <> ();
      final StringBuilder aXml = new StringBuilder ("<!DOCTYPE r [\n");
      final int nEntities = Generators.ints (0, MAX_ENTITIES).generate (aCS).intValue ();
      for (int i = 0; i < nEntities; i++)
      {
        final Piece aValue = _pieces (aCS, EContext.ENTITY_VALUE, aEntities, MAX_ENTITY_PIECES);
        final Entity aEntity = new Entity ("e" + i, aValue);
        aEntities.add (aEntity);
        aXml.append ("<!ENTITY ").append (aEntity.m_sName).append (" \"").append (aValue.m_sLiteral).append ("\">\n");
      }
      aXml.append ("]>\n<r");
      final StringBuilder aStartTag = new StringBuilder ("<r");
      int nExpansions = 0;
      long nSize = 0;
      int nMax = 0;
      final int nAttrs = Generators.ints (0, 3).generate (aCS).intValue ();
      for (int i = 0; i < nAttrs; i++)
      {
        final Piece aValue = _pieces (aCS, EContext.ATTRIBUTE, aEntities, 8);
        aXml.append (" a").append (i).append ("=\"").append (aValue.m_sLiteral).append ('"');
        aStartTag.append (" a").append (i).append ("=\"").append (aValue.m_sAttrValue).append ('"');
        nExpansions += aValue.m_nExpansions;
        nSize += aValue.m_nExpandedSize;
        nMax = Math.max (nMax, aValue.m_nMaxEntitySize);
      }
      aXml.append ('>');
      final List <Piece> aContent = new ArrayList <> ();
      aContent.add (_pieces (aCS, EContext.CONTENT, aEntities, 10));
      if (bReferenceAll)
        for (final Entity aEntity : aEntities)
          aContent.add (_reference (aEntity));
      final Piece aBody = _join (aContent);
      aXml.append (aBody.m_sLiteral).append ("</r>");
      nExpansions += aBody.m_nExpansions;
      nSize += aBody.m_nExpandedSize;
      nMax = Math.max (nMax, aBody.m_nMaxEntitySize);

      final List <String> aExpected = new ArrayList <> ();
      aExpected.add (aStartTag.append ('>').toString ());
      aExpected.addAll (aBody.m_aEvents);
      aExpected.add ("</r>");
      return new DocSample (aXml.toString (),
                            ScannerTestHelper.merge (aExpected),
                            nExpansions,
                            nSize,
                            nMax,
                            Generators.of (EParserFlavour.values ()).generate (aCS),
                            Generators.ints (1, 64).generate (aCS).intValue (),
                            Generators.ints (1, 9).generate (aCS).intValue ());
    };
  }

  /**
   * Parses the sample and checks that it is accepted with the expected events iff
   * <code>bExpectAccepted</code>.
   */
  private static void _check (@NonNull final DocSample aSample,
                              final boolean bExpectAccepted,
                              @NonNull final Consumer <XmlParserSettings> aSettings) throws Exception
  {
    List <String> aEvents = null;
    SAXParseException aError = null;
    try
    {
      aEvents = SaxParseHelper.parse (aSample.m_sXml,
                                      aSample.m_eFlavour,
                                      aSample.m_nBufferSize,
                                      aSample.m_nChunk,
                                      aSettings);
    }
    catch (final SAXParseException ex)
    {
      aError = ex;
    }
    if (bExpectAccepted)
    {
      if (aError != null)
        fail ("Expected the document to be accepted, but got: " + aError.getMessage ());
      assertEquals (aSample.m_aExpectedEvents, aEvents);
    }
    else
      assertTrue ("Expected a fatal error, but the document was accepted", aError != null);
  }

  @Test
  public void testExpansionInContentAndAttributeValues ()
  {
    new PropertyChecker ().setTries (1000)
                          .forAll (_docs (false),
                                   aSample -> _check (aSample, true, aSettings -> aSettings.setSecureProcessing (false)));
  }

  @Test
  public void testEntityExpansionLimit ()
  {
    // the limit is a random distance around the expansion count of the reference, or 0 (none)
    new PropertyChecker ().setTries (1000)
                          .forAll (_docs (false), Generators.ints (-3, 3), Generators.booleans (), (aSample, aDelta, aUnlimited) -> {
                            final int nLimit = aUnlimited.booleanValue () ? 0 : Math.max (1,
                                                                                          aSample.m_nExpansions + aDelta.intValue ());
                            final boolean bAccepted = nLimit == 0 || aSample.m_nExpansions <= nLimit;
                            _check (aSample,
                                    bAccepted,
                                    aSettings -> aSettings.setSecureProcessing (false).setEntityExpansionLimit (nLimit));
                          });
  }

  @Test
  public void testEntitySizeLimits ()
  {
    // every entity is referenced, so that the largest declared entity is also the largest expanded
    // one; the limits are random distances around the sizes of the reference, or 0 (none)
    new PropertyChecker ().setTries (1000)
                          .forAll (_docs (true),
                                   Generators.ints (-3, 3),
                                   Generators.ints (-3, 3),
                                   Generators.ints (0, 3),
                                   (aSample, aTotalDelta, aMaxDelta, aUnlimited) -> {
                                     final int nTotalLimit = (aUnlimited.intValue () & 1) != 0 ? 0
                                                                                              : (int) Math.max (1,
                                                                                                                aSample.m_nExpandedSize +
                                                                                                                   aTotalDelta.intValue ());
                                     final int nMaxLimit = (aUnlimited.intValue () & 2) != 0 ? 0
                                                                                            : Math.max (1,
                                                                                                        aSample.m_nMaxEntitySize +
                                                                                                           aMaxDelta.intValue ());
                                     final boolean bAccepted = (nTotalLimit == 0 || aSample.m_nExpandedSize <= nTotalLimit) &&
                                                               (nMaxLimit == 0 || aSample.m_nMaxEntitySize <= nMaxLimit);
                                     _check (aSample,
                                             bAccepted,
                                             aSettings -> aSettings.setSecureProcessing (false)
                                                                   .setTotalEntitySizeLimit (nTotalLimit)
                                                                   .setMaxGeneralEntitySize (nMaxLimit));
                                   });
  }
}
