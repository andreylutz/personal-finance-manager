"""Verify the packaged CLI and its Docker data volume."""

import secrets
import subprocess
import sys
import uuid


def run_cli(image, volume, commands):
    result = subprocess.run(
        [
            "docker", "run", "--rm", "-i", "--network", "none",
            "--mount", f"type=volume,source={volume},target=/app/work", image,
        ],
        input="\n".join(commands) + "\n",
        encoding="utf-8",
        capture_output=True,
        timeout=60,
    )
    if result.returncode:
        raise RuntimeError(f"The CLI container exited with status {result.returncode}")
    if "Ошибка" in result.stdout or "Неизвестная команда" in result.stdout:
        raise RuntimeError("The CLI reported an error while processing the test commands")
    return result.stdout


def require_output(output, *markers):
    for marker in markers:
        if marker not in output:
            raise AssertionError(f"Missing expected CLI output: {marker}")


def test_finance_workflow(image):
    volume = f"personal-finance-e2e-{uuid.uuid4().hex}"
    password = secrets.token_urlsafe(18)
    subprocess.run(["docker", "volume", "create", volume], check=True, stdout=subprocess.DEVNULL)
    try:
        output = run_cli(
            image,
            volume,
            [
                "register", "ci-user", password,
                "login", "ci-user", password,
                "category add", "income", "Зарплата",
                "category add", "expense", "Продукты",
                "income add", "1", "1000", "Сценарий дохода",
                "expense add", "1", "200", "Сценарий расхода",
                "budget set", "1", "500",
                "report categories",
                "export", "exports/statement.json",
                "exit",
            ],
        )
        totals = (
            "Общие доходы: 1000.00",
            "Общие расходы: 200.00",
            "Баланс: 800.00",
            "Продукты | Расход: 200.00 | Лимит: 500.00 | Остаток: 300.00",
        )
        require_output(
            output,
            "Пользователь ci-user зарегистрирован.",
            "Вход выполнен: ci-user.",
            "Сводный отчёт и финансовые данные экспортированы.",
            *totals,
        )
        print("PASS CLI registration, income, expense, budget, report and export")

        reopened = run_cli(
            image, volume, ["login", "ci-user", password, "history", "report categories", "exit"]
        )
        require_output(
            reopened,
            "Вход выполнен: ci-user.",
            "| Доход | 1000.00 | Зарплата | Сценарий дохода",
            "| Расход | 200.00 | Продукты | Сценарий расхода",
            *totals,
        )
        print("PASS a new container reopened the same volume and restored the wallet and budget")
    finally:
        subprocess.run(["docker", "volume", "rm", volume], check=True, stdout=subprocess.DEVNULL)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("Usage: python3 scripts/e2e.py IMAGE")
    test_finance_workflow(sys.argv[1])
