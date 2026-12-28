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
package com.helger.xmlparser.sax;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.base.string.StringHelper;
import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Property based test of the ID and IDREF validity constraints (XML 1.0 section 3.3.1). Random
 * documents have ID attributes on several element types and IDREF/IDREFS references (specified or
 * defaulted from the DTD, with extra white space), so that some IDs are duplicated and some
 * references dangle. The reference is computed by the test from the attribute values: the set of
 * duplicated ID values and the set of referenced names that are no ID value. In validating mode
 * the reported validity errors must name exactly these values; in non-validating mode no error may
 * be reported.
 *
 * @author Philip Helger
 */
public final class IdRefValidationPropertyTest
{
  private static final String [] NAMES = { "n1", "n2", "n3", "n4" };
  private static final String [] PADDING = { "", " ", "  " };
  private static final Pattern DUPLICATE_ID = Pattern.compile ("The ID value '([^']*)' is not unique.*");
  private static final Pattern DANGLING_IDREF = Pattern.compile ("The IDREF '([^']*)' does not match.*");

  /** The attribute types of the test DTD */
  private enum EKind
  {
    ID,
    IDREF,
    IDREFS
  }

  /** One attribute of an element */
  private record Attr (@NonNull String name, @NonNull EKind kind, @NonNull String rawValue)
  {}

  /** An element of a random document: r (root), e, f or g */
  private static final class Elem
  {
    private final String m_sName;
    private final List <Attr> m_aAttrs = new ArrayList <> ();
    private final List <Elem> m_aChildren = new ArrayList <> ();

    Elem (@NonNull final String sName)
    {
      m_sName = sName;
    }

    @Nullable
    Attr getAttr (@NonNull final String sName)
    {
      for (final Attr aAttr : m_aAttrs)
        if (aAttr.name ().equals (sName))
          return aAttr;
      return null;
    }

    void appendRecursive (@NonNull final StringBuilder aSB)
    {
      aSB.append ('<').append (m_sName);
      for (final Attr aAttr : m_aAttrs)
        aSB.append (' ').append (aAttr.name ()).append ("=\"").append (aAttr.rawValue ()).append ('"');
      if (m_aChildren.isEmpty ())
        aSB.append ("/>");
      else
      {
        aSB.append ('>');
        for (final Elem aChild : m_aChildren)
          aChild.appendRecursive (aSB);
        aSB.append ("</").append (m_sName).append ('>');
      }
    }
  }

  /** A random document with the parser settings */
  private static final class Sample
  {
    private String m_sToDefault;
    private String m_sListDefault;
    private Elem m_aRoot;
    private boolean m_bValidating;
    private EParserFlavour m_eFlavour;
    private int m_nBufferSize;

    @NonNull
    String getDocument ()
    {
      final StringBuilder aSB = new StringBuilder ("<!DOCTYPE r [\n");
      aSB.append ("<!ELEMENT r ANY><!ELEMENT e ANY><!ELEMENT f ANY><!ELEMENT g ANY>\n");
      aSB.append ("<!ATTLIST r rid ID #IMPLIED>\n");
      aSB.append ("<!ATTLIST e id ID #IMPLIED ref IDREF #IMPLIED refs IDREFS #IMPLIED>\n");
      aSB.append ("<!ATTLIST f key ID #IMPLIED to IDREF ")
         .append (m_sToDefault == null ? "#IMPLIED" : "\"" + m_sToDefault + "\"")
         .append (">\n");
      aSB.append ("<!ATTLIST g list IDREFS ")
         .append (m_sListDefault == null ? "#IMPLIED" : "\"" + m_sListDefault + "\"")
         .append (">\n]>\n");
      m_aRoot.appendRecursive (aSB);
      return aSB.toString ();
    }

    @Override
    public String toString ()
    {
      return getDocument () + " validating=" + m_bValidating + " " + m_eFlavour + " buffer=" + m_nBufferSize;
    }
  }

  /** Random documents with random settings */
  private static final IGenerator <Sample> SAMPLES = aChoices -> {
    final Sample ret = new Sample ();
    ret.m_bValidating = _draw (aChoices, 3) != 0;
    ret.m_eFlavour = _draw (aChoices, 1) == 0 ? EParserFlavour.FAST : EParserFlavour.COMPACT;
    ret.m_nBufferSize = _draw (aChoices, 1) == 0 ? -1 : 1 + _draw (aChoices, 15);
    ret.m_sToDefault = _draw (aChoices, 1) == 0 ? null : _drawValue (aChoices, EKind.IDREF);
    ret.m_sListDefault = _draw (aChoices, 1) == 0 ? null : _drawValue (aChoices, EKind.IDREFS);
    ret.m_aRoot = new Elem ("r");
    _drawAttr (aChoices, ret.m_aRoot, "rid", EKind.ID);
    final int nChildren = _draw (aChoices, 8);
    for (int i = 0; i < nChildren; i++)
      ret.m_aRoot.m_aChildren.add (_drawElementRecursive (aChoices, 1));
    return ret;
  };

  private static int _draw (@NonNull final ChoiceSequence aChoices, final int nMax)
  {
    return (int) aChoices.draw (nMax);
  }

  @NonNull
  private static String _drawPadding (@NonNull final ChoiceSequence aChoices)
  {
    return PADDING[_draw (aChoices, PADDING.length - 1)];
  }

  @NonNull
  private static String _drawValue (@NonNull final ChoiceSequence aChoices, @NonNull final EKind eKind)
  {
    final StringBuilder aSB = new StringBuilder (_drawPadding (aChoices));
    final int nNames = eKind == EKind.IDREFS ? 1 + _draw (aChoices, 2) : 1;
    for (int i = 0; i < nNames; i++)
    {
      if (i > 0)
        aSB.append (' ').append (_drawPadding (aChoices));
      aSB.append (NAMES[_draw (aChoices, NAMES.length - 1)]);
    }
    return aSB.append (_drawPadding (aChoices)).toString ();
  }

  private static void _drawAttr (@NonNull final ChoiceSequence aChoices,
                                 @NonNull final Elem aElem,
                                 @NonNull final String sName,
                                 @NonNull final EKind eKind)
  {
    if (_draw (aChoices, 1) == 1)
      aElem.m_aAttrs.add (new Attr (sName, eKind, _drawValue (aChoices, eKind)));
  }

  @NonNull
  private static Elem _drawElementRecursive (@NonNull final ChoiceSequence aChoices, final int nDepth)
  {
    final Elem ret;
    switch (_draw (aChoices, 2))
    {
      case 0:
        ret = new Elem ("e");
        _drawAttr (aChoices, ret, "id", EKind.ID);
        _drawAttr (aChoices, ret, "ref", EKind.IDREF);
        _drawAttr (aChoices, ret, "refs", EKind.IDREFS);
        break;
      case 1:
        ret = new Elem ("f");
        _drawAttr (aChoices, ret, "key", EKind.ID);
        _drawAttr (aChoices, ret, "to", EKind.IDREF);
        break;
      default:
        ret = new Elem ("g");
        _drawAttr (aChoices, ret, "list", EKind.IDREFS);
        break;
    }
    if (nDepth > 0)
    {
      final int nChildren = _draw (aChoices, 2);
      for (int i = 0; i < nChildren; i++)
        ret.m_aChildren.add (_drawElementRecursive (aChoices, nDepth - 1));
    }
    return ret;
  }

  /**
   * @return The names of a tokenised attribute value after normalisation (XML 1.0 section 3.3.3)
   */
  @NonNull
  private static List <String> _tokens (@NonNull final String sRaw)
  {
    final List <String> ret = new ArrayList <> ();
    for (final String s : StringHelper.getExplodedArray (' ', sRaw))
      if (!s.isEmpty ())
        ret.add (s);
    return ret;
  }

  private static void _collectRecursive (@NonNull final Elem aElem,
                                         @NonNull final Sample aSample,
                                         @NonNull final List <String> aIDs,
                                         @NonNull final List <String> aRefs)
  {
    for (final Attr aAttr : aElem.m_aAttrs)
      if (aAttr.kind () == EKind.ID)
        aIDs.addAll (_tokens (aAttr.rawValue ()));
      else
        aRefs.addAll (_tokens (aAttr.rawValue ()));
    // defaulted references (XML 1.0 section 3.3.2: the declared default is the attribute value)
    if (aElem.m_sName.equals ("f") && aElem.getAttr ("to") == null && aSample.m_sToDefault != null)
      aRefs.addAll (_tokens (aSample.m_sToDefault));
    if (aElem.m_sName.equals ("g") && aElem.getAttr ("list") == null && aSample.m_sListDefault != null)
      aRefs.addAll (_tokens (aSample.m_sListDefault));
    for (final Elem aChild : aElem.m_aChildren)
      _collectRecursive (aChild, aSample, aIDs, aRefs);
  }

  /**
   * The reference: VC ID (values unique) and VC IDREF (every name matches an ID value).
   */
  @NonNull
  private static Set <String> _expectedErrors (@NonNull final Sample aSample)
  {
    final Set <String> ret = new TreeSet <> ();
    if (!aSample.m_bValidating)
      return ret;
    final List <String> aIDs = new ArrayList <> ();
    final List <String> aRefs = new ArrayList <> ();
    _collectRecursive (aSample.m_aRoot, aSample, aIDs, aRefs);
    final Set <String> aSeen = new HashSet <> ();
    for (final String sID : aIDs)
      if (!aSeen.add (sID))
        ret.add ("duplicate ID " + sID);
    for (final String sRef : aRefs)
      if (!aSeen.contains (sRef))
        ret.add ("dangling IDREF " + sRef);
    return ret;
  }

  @NonNull
  private static Set <String> _actualErrors (@NonNull final Sample aSample) throws Exception
  {
    final Set <String> ret = new TreeSet <> ();
    final PhXmlXMLReader aReader = new PhXmlXMLReader (aSample.m_eFlavour);
    aReader.setFeature ("http://xml.org/sax/features/validation", aSample.m_bValidating);
    aReader.getSettings ().setCharBufferSize (aSample.m_nBufferSize);
    aReader.setErrorHandler (new DefaultHandler ()
    {
      @Override
      public void error (final SAXParseException ex)
      {
        final String sMsg = ex.getMessage ();
        final Matcher aDuplicate = DUPLICATE_ID.matcher (sMsg);
        final Matcher aDangling = DANGLING_IDREF.matcher (sMsg);
        if (aDuplicate.matches ())
          ret.add ("duplicate ID " + aDuplicate.group (1));
        else
          if (aDangling.matches ())
            ret.add ("dangling IDREF " + aDangling.group (1));
          else
            ret.add ("other error: " + sMsg);
      }
    });
    aReader.parse (new InputSource (new NonBlockingStringReader (aSample.getDocument ())));
    return ret;
  }

  @Test
  public void testIdRefErrorsEqualReference ()
  {
    new PropertyChecker ().setTries (1000).forAll (SAMPLES, aSample -> {
      assertEquals (aSample.toString (), _expectedErrors (aSample), _actualErrors (aSample));
    });
  }
}
