/*
 * Portions created by Ernie Rael are
 * Copyright (C) 2026 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 */

/**
 * Validation of a component's value, and the visual indication of a component's
 * state.
 *
 * <h2>Validation</h2>
 * A {@code Validator} adds an application check to one component. When it reports
 * that the value is not valid, the value is not written to the database.
 * {@code TextComponentValidator} is a convenient base for text components. For a
 * simple condition, {@code SsComponent.setTextValidationCondition} avoids writing a
 * class.
 *
 * <h2>Component state and decoration</h2>
 * {@code ComponentState} names the states a bound component can be in: clean,
 * modified or in error, each with or without focus. A {@code Decorator} shows that
 * state on the
 * component itself; a {@code TextDecorator} shows it by changing the style of the
 * component's text.
 * <p>
 * Two decorator styles are provided: {@code BorderDecorator} draws a border around
 * the component and {@code BackgroundDecorator} changes its background. The style
 * for the whole application is chosen with a global {@code DecoratorStyle} option;
 * one component can be given its own with {@code SsComponent.setDecorator}.
 * <p>
 * (TODO: A picture of each state in each style belongs here.)
 *
 * <h2>Text styles</h2>
 * {@code TextStyles} manages named text styles, which can inherit from one another
 * and can be loaded from either a json or properties file.
 * {@code ComponentStateTextDecorator}
 * applies a named style according to {@code ComponentState}.
 * An app can use {@code TextStyles.applyStyle(jComponent, style)} directly.
 * <br>(TODO: picture some TextStyles.)
 *
 * <h2>Writing a decorator style</h2>
 * Extend {@code DecoratorFactoryBase} and register it with
 * {@code @ServiceProvider(path = DecoratorFactory.DECORATOR_PATH,
 * service = DecoratorFactory.class)}. {@code BaseDecorator},
 * {@code BaseTextDecorator} and {@code FocusDecorator} are starting points;
 * {@code SsCompFocusListener} deals with components whose focus is held by a
 * child, such as an editable combo box.
 */
package dev.visdb.seesaw.decorators;
