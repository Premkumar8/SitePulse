"""Prints a one-time pairing code: python -m sitepulse.pair"""

from .api import Services
from .config import Config

if __name__ == "__main__":
    print("Pairing code (valid for 10 minutes):", Services(Config()).new_pairing_code())
