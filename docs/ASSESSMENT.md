# Соответствие критериям Promo IT

Таблица связывает каждый из 19 критериев с реальным кодом и проверками.
Баллы в первом столбце — максимумы из задания, всего 50. Это не выставленная
оценка: окончательное решение принимает преподаватель. Для архитектуры и
документации необходим просмотр кода и текста; unit-тест не доказывает SOLID.

Полная локальная проверка: `mvn clean verify`. Отдельный класс:
`mvn -Dtest=TransferServiceTest test`. Все пути ниже относятся к этому репозиторию.

| № и критерий, максимум | Где реализовано | Как проверить | Автоматическое подтверждение | Ограничения / статус |
| --- | --- | --- | --- | --- |
| 1. Авторизация — 2 | `User`, `PasswordHash`, `PasswordHasher`, `AuthenticationService`, `SessionService` | `register`, `login`, неверный пароль, `logout`, вход другим пользователем; посмотреть JSON без открытого пароля | [AuthenticationServiceTest](../src/test/java/com/personalfinance/service/AuthenticationServiceTest.java): `rejectsWrongPasswordWithoutStartingSessionAndAllowsRetry`; [PasswordHasherTest](../src/test/java/com/personalfinance/security/PasswordHasherTest.java): `usesDifferentSaltsAndHashesForTheSamePassword` | Одна активная сессия; ввод через Scanner может быть видимым в терминале. |
| 2. CLI — 2 | `ConsoleApplication`, `ConsoleInput`, `DataCommands` | Ввести `help`, неизвестную команду и `exit` | [ConsoleApplicationTest](../src/test/java/com/personalfinance/cli/ConsoleApplicationTest.java): `continuesAfterUnknownCommand`, `showsAvailableCommandsForHelp` | Последовательный диалог; команды перечислены в справке. |
| 3. Доходы и расходы — 4 | `Transaction`, `FinanceService`, `MoneyUtils` | Создать обе категории, добавить доход/расход; проверить `history` и `balance` | [FinanceServiceTest](../src/test/java/com/personalfinance/service/FinanceServiceTest.java): `addsIncomeToCurrentUsersWallet`, `rejectsAnotherUsersCategory` | Обычный расход может дать отрицательный баланс; суммы операций только положительные. |
| 4. Кошелёк — 3 | `Wallet`, `WalletRepository` и его реализации | Добавить несколько операций; баланс равен сумме доходов минус расходы; сменить пользователя | [WalletTest](../src/test/java/com/personalfinance/domain/model/WalletTest.java): `calculatesTotalsFromHistory`, `exposesOnlyUnmodifiableSnapshots`; [FinanceServiceTest](../src/test/java/com/personalfinance/service/FinanceServiceTest.java): `keepsOperationsIndependentWhenSwitchingUsers` | Рассчитан на небольшую историю в памяти; баланс не хранится отдельно. |
| 5. Категории и бюджеты — 5 | `Category`, `CategoryNameValidator`, `Budget`, `CategoryService`, `BudgetService` | Создать дубликат, задать бюджет расхода, проверить отсутствие/ноль/перерасход | [CategoryServiceTest](../src/test/java/com/personalfinance/service/CategoryServiceTest.java): `rejectsDuplicateCategoryNameWithoutChangingList`; [BudgetServiceTest](../src/test/java/com/personalfinance/service/BudgetServiceTest.java): `distinguishesMissingBudgetFromZeroLimit`, `rejectsBudgetForIncomeCategory` | Бюджет охватывает всю историю; автоматического месячного сброса нет. |
| 6. Статистика — 4 | `ReportService`, `FinancialReport`, `CategoryReport`, вывод CLI | Выполнить контрольный пример из README: 63000 доходов, 8300 расходов, 54700 баланс, остатки 3200 / 0 / -500 | [FinalWorkflowTest](../src/test/java/com/personalfinance/cli/FinalWorkflowTest.java): `reproducesCustomerExampleAndCategoryDateSelectionThroughConsole`; [ReportServiceTest](../src/test/java/com/personalfinance/service/ReportServiceTest.java): `calculatesTotalsCategoryAmountsAndBudgetBalances` | Отчёт возвращает данные, не печатает из сервиса. |
| 7. Оповещения — 3 | `AlertService`, `FinancialAlert`, `AlertPrinter` | Потратить 80%, затем больше лимита; повторить просмотр без новых нарушений | [AlertServiceTest](../src/test/java/com/personalfinance/service/AlertServiceTest.java): `evaluatesBudgetBoundariesWithoutRounding`, `suppressesRepeatedWarningsButEmitsNewSeverity` | Уведомления через CLI; состояние повторов хранится до завершения процесса. |
| 8. Сохранение и загрузка — 3 | `JsonUserStorage`, `JsonWalletStorage`, `PersistentUserRepository`, `PersistentWalletRepository`, `AtomicFileWriter` | Зарегистрироваться, внести данные, выйти, запустить снова и войти; проверить повреждённый файл на копии данных | [PersistenceWorkflowTest](../src/test/java/com/personalfinance/cli/PersistenceWorkflowTest.java): `savesWalletOnLogoutExitOrEndOfInputAndRestoresAfterRestart`, `corruptedWalletPreventsLoginWithoutBlockingAnotherUserOrOverwritingFile`; [AtomicStorageTest](../src/test/java/com/personalfinance/infrastructure/persistence/AtomicStorageTest.java): `failedReplacementPreservesOriginalAndRemovesTemporaryFile` | Одна атомарная замена для одного файла. Принудительное завершение может потерять изменения в памяти. |
| 9. Валидация — 2 | Конструкторы моделей, `MoneyUtils`, сервисы, `JsonFiles`, `PersistenceMapper` | Ввести пустую/нулевую/отрицательную сумму, дробную часть 12.345; импортировать неверный JSON | [MoneyUtilsTest](../src/test/java/com/personalfinance/util/MoneyUtilsTest.java); [DataExchangeServiceTest](../src/test/java/com/personalfinance/service/DataExchangeServiceTest.java): `rejectsInvalidImportWithoutChangingCurrentWalletOrSavedFile` | Проверяются пользовательские данные и файловые связи; финансовые ошибки не скрываются. |
| 10. Разделение по классам — 2 | Пакеты `domain`, `service`, `repository`, `infrastructure`, `security`, `cli`; сборка зависимостей в `Main` | Просмотреть направление зависимостей; убедиться, что сервисы не читают консоль и модели не работают с файлами | Сервисные классы тестов запускают поведение без CLI; [FinalWorkflowTest](../src/test/java/com/personalfinance/cli/FinalWorkflowTest.java) проверяет сборку компонентов | Подтверждается также ревью. `ConsoleApplication` остаётся самым большим классом, но содержит диалоги и вывод, без финансовых расчётов. |
| 11. Гибкие выборки — 2 | `ReportService.generateReport(Set<UUID>, LocalDate, LocalDate)`, `report filter` | Выбрать несколько категорий через запятую и две даты; проверить пустую выборку и неправильный номер | [ReportFilteringTest](../src/test/java/com/personalfinance/service/ReportFilteringTest.java): `appliesCategoryAndDateFiltersTogetherWithoutChangingWallet`, `includesBothWholeBoundaryDates`, `returnsZeroAmountsAndKeepsSelectedCategoriesWhenNothingMatches` | Итоги фильтруются; остатки бюджетов считаются по полной истории и подписаны в CLI. |
| 12. Редактирование категорий и бюджетов — 2 | `Wallet.renameCategory`, `CategoryService`, `BudgetService.setBudget` | Переименовать категорию с операциями и бюджетом; изменить лимит и проверить историю | [CategoryServiceTest](../src/test/java/com/personalfinance/service/CategoryServiceTest.java): `preservesTransactionsAndBudgetWhenRenamingCategory`; [BudgetServiceTest](../src/test/java/com/personalfinance/service/BudgetServiceTest.java): `replacesLimitWithoutChangingHistoryOrBalance` | UUID сохраняется; изменение типа категории не предусмотрено. |
| 13. Экспорт и импорт — 2 | `DataExchangeService`, `ImportPreview`, `FinancialDataStorage`, `JsonFinancialDataStorage`, команды `export` / `import` | Экспортировать в новый файл, изменить кошелёк, импортировать с `yes`; повторить с `no` и ошибочным файлом | [DataExchangeServiceTest](../src/test/java/com/personalfinance/service/DataExchangeServiceTest.java): `exportsSummaryAndWalletWithoutCredentials`, `replacesWalletAfterValidationAndRepeatedImportDoesNotDuplicateTransactions`; [FinalWorkflowTest](../src/test/java/com/personalfinance/cli/FinalWorkflowTest.java): `cancellingImportOrReachingEndOfInputKeepsCurrentWallet` | Полная замена собственного кошелька. Экспорт — общий сводный отчёт и полное состояние, без авторизации; фильтрованные отчёты отдельно не экспортируются. Импорт не меняет переводы. |
| 14. Расширенные оповещения — 2 | `AlertService`: расходы выше доходов, нулевой баланс, сброс завершившегося условия | Получить отрицательный баланс, восстановить его доходом, снова нарушить; переключить пользователя | [AlertServiceTest](../src/test/java/com/personalfinance/service/AlertServiceTest.java): `warnsAboutExpensesExceedingIncomeOnceUntilRecovery`, `warnsAboutZeroBalanceOncePerOccurrenceWithExistingTransactions`, `keepsWarningStateIndependentForEachUserAndAcrossLogin` | Для пустого кошелька предупреждение о нуле не выводится; после перезапуска активные условия оцениваются заново. |
| 15. UX CLI — 2 | Справка, приглашения ввода, обработка ошибок/EOF, предварительный итог импорта | Названия с пробелами, неизвестная команда, неверная сумма, EOF посреди команды, отмена импорта | [ConsoleApplicationTest](../src/test/java/com/personalfinance/cli/ConsoleApplicationTest.java): `addsListsAndRenamesCategoryWithSpacesInName`, `reportsInvalidAmountWithoutAddingOperation`; [FinalWorkflowTest](../src/test/java/com/personalfinance/cli/FinalWorkflowTest.java): `newCommandsRequireLoginBeforeAskingForFileOrRecipient` | Ввод команды и аргументов по отдельным строкам; команда для отмены любого диалога не предусмотрена. |
| 16. Unit- и интеграционные тесты — 3 | 20 классов в `src/test/java`, JUnit 5, `@TempDir` для файлов | `mvn test`; изучить отчёты `target/surefire-reports` | 273 выполнения, включая параметризованные случаи; [FinalWorkflowTest](../src/test/java/com/personalfinance/cli/FinalWorkflowTest.java), [PersistenceWorkflowTest](../src/test/java/com/personalfinance/cli/PersistenceWorkflowTest.java), модульные тесты сервисов и моделей | Набор сокращён с 555 проверок по просьбе автора. Процент покрытия не измеряется; тесты не моделируют аппаратное отключение питания. |
| 17. Архитектура — 3 | Композиция моделей, неизменяемые значения, контракты репозиториев, конструкторная передача зависимостей | Просмотреть README и классы, объяснить ответственность каждого слоя; запустить сервисные тесты без Scanner | [WalletTest](../src/test/java/com/personalfinance/domain/model/WalletTest.java): `copyCanChangeWithoutAffectingOriginal`; [PersistentRepositoriesTest](../src/test/java/com/personalfinance/infrastructure/persistence/PersistentRepositoriesTest.java): `failedSaveDoesNotReplaceCachedWalletOrPreviouslySavedData` | SOLID оценивается ревью, а не одним тестом. Полная потокобезопасность не заявляется. |
| 18. Сборка и автоматизация — 2 | `pom.xml`, Spotless, Shade, [.github/workflows/build.yml](../.github/workflows/build.yml) | `mvn clean verify`, запуск JAR; после push открыть Actions | Локальные JUnit-тесты и `spotless:check` включены в Maven `verify` | Workflow подготовлен для push и pull request. Запуск именно на GitHub не выполнялся: коммит и push остаются у автора. Этот пункт нельзя считать полностью подтверждённым удалённо. |
| 19. Документация — 2 | [README.md](../README.md), эта таблица, полезные комментарии публичных контрактов | Выполнить пример README, сверить команды с `help`, проверить описанные ограничения | [ConsoleApplicationTest](../src/test/java/com/personalfinance/cli/ConsoleApplicationTest.java): `showsAvailableCommandsForHelp`; [FinalWorkflowTest](../src/test/java/com/personalfinance/cli/FinalWorkflowTest.java): `reproducesCustomerExampleAndCategoryDateSelectionThroughConsole` | Читабельность и полнота требуют просмотра преподавателем; тест справки не доказывает качество всей документации. |

## Дополнительное задание: переводы

`TransferService` определяет отправителя по сессии, проверяет получателя, запрет
перевода себе, положительную сумму и достаточность баланса. Подготавливает расход
и доход с разными UUID операций и общим `transferId` в копиях двух кошельков.
`saveTransfer` сохраняет пару до замены состояния репозитория.

Проверки в [TransferServiceTest](../src/test/java/com/personalfinance/service/TransferServiceTest.java):

- `persistsBothSidesWithSharedTransferIdAndIndependentTransactionIds` — два файла,
  общий идентификатор, суммы и неизменность текущей сессии.
- `rejectsInvalidOrUnaffordableAmountWithoutChangingEitherWallet` — ноль,
  отрицательная сумма, лишняя точность, недостаточный баланс.
- `rejectsMissingRecipientAndSelfTransfer` — неизвестный получатель и перевод себе.
- `failedPairSaveDoesNotPublishPreparedWallets` — неудача не меняет живые кошельки.

[AtomicStorageTest](../src/test/java/com/personalfinance/infrastructure/persistence/AtomicStorageTest.java)
проверяет точное восстановление первого файла при ошибке записи второго и
явное сообщение при неудаче самого отката. Сквозной тест
`FinalWorkflowTest.transfersExportsImportsAndRestartsBothUsersWithoutLosingLinkedHistory`
проверяет CLI, импорт, сохранение и загрузку обеих сторон.

Гарантия ограничена обработкой обычных исключений и доступностью файловой
системы для отката. Аварийное завершение между двумя заменами файлов не покрыто
единой транзакцией. Импорт одного кошелька не может отменить или изменить его
ранее созданные переводы: это отдельно проверяется в `DataExchangeServiceTest`.

## Итог ревью

Обнаруженная при финальной проверке проблема устранена: `Wallet` больше не
принимает операцию или бюджет для категории, которой нет в его коллекции.
Проверяется и соответствие типа. Это не позволяет расходиться итогам истории
и отчётов, построенных по категориям. Проверка:
`WalletTest.rejectsUnknownOrMismatchedCategory` и
`WalletTest.rejectsBudgetForUnknownOrIncomeCategory`.

Баланс выводится из истории, копии коллекций защищены, доступ сервисов привязан
к текущему пользователю, повреждённые файлы не затираются пустыми данными,
пароли отделены от финансового экспорта. В проект не добавлены база данных,
Spring, REST, Docker или искусственные иерархии наследования.

Полную оценку 50/50 эта таблица не выставляет. Особого внимания преподавателя
требуют ограниченная атомарность пары файлов переводов, принятые правила импорта,
бюджеты за всю историю и фактический удалённый запуск GitHub Actions.

## Фактически выполненные проверки

На 29.11.2026 локальная команда `mvn --batch-mode clean verify` с JDK 17.0.17
завершилась успешно: 20 классов тестов, 273 выполнения, 0 ошибок, 0 падений,
0 пропусков. Форматирование всех 75 Java-файлов прошло проверку Spotless.

Готовый JAR дополнительно запущен восемь раз в отдельных процессах Java 17
с временными данными вне репозитория. Проверены пример README, восстановление
после перезапуска, старый JSON без `transferId`, экспорт без паролей,
импорт и защита переводов от отката, обе стороны перевода, сохранение по EOF
и код завершения 1 при повреждённом реестре. Проверено наличие Jackson и
отсутствие JUnit в JAR, версия байткода Java 17.

POM разобран как XML, workflow — как YAML; проверены события push/pull_request,
права чтения и выбор Java 17. Локальные ссылки документации проверены.
Удалённый запуск workflow на GitHub не выполнялся; оценка преподавателя
и процент покрытия тестами не определялись.
