/* *****************************************************************************
 * Portions created by Ernie Rael are
 * Copyright (C) 2026 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 * ****************************************************************************/
package dev.visdb.seesaw.datasources;

import java.sql.SQLException;

/**
 * Like {@link java.util.function.BiFunction}, but {@code apply} may throw
 * SQLException.
 * @param <T> the type of the first input
 * @param <U> the type of the second input
 * @param <R> the type of the result
 */
@FunctionalInterface
public interface SqlBiFunction<T, U, R> {
  /**
   * Run the function.
   * @param t the first input
   * @param u the second input
   * @return the result
   * @throws SQLException
   */
  R apply(T t, U u) throws SQLException;
}
// vi: sw=2 ts=8
