#!/usr/bin/env python3
"""Looks for taps that get lost right after the first minute with the app."""
import re
import time

from phones import PACKAGE, NotThere, Phone, finish, first_minute, install, phones, start, step

ariadne = Phone("emulator-5554", "Ariadne")
nikos = Phone("emulator-5556", "Nikos")

step("Both phones start", vital=True)(start)
step("Installing", vital=True)(install)

for number in range(9):
    @step(f"Round {number}")
    def _():
        lost = []
        for phone in phones:
            phone.sh(f"pm clear {PACKAGE}")
        first_minute()
        for phone in phones:
            phone.await_(re.compile(r"\d+ phones? in reach"), seconds=60)
        for phone in phones:
            phone.picture("found")
        for phone in phones:
            for attempt in range(5):
                phone.tap("Radar")
                try:
                    phone.await_("Write to a name", seconds=5)
                    break
                except NotThere:
                    lost.append(phone.name)
                    phone.picture("lost")
                    print(f"    {phone.name} lost tap {attempt}, {phone.speed(PACKAGE, lambda: time.sleep(1))}")
                    print(phone.touches())
                    print(phone.sh("logcat -d -v time -t 150 *:I")[-9000:])
        return f"Lost: {lost}"

finish()
